package zoro.infrastructure.net;

import com.google.gson.Gson;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import zoro.application.ports.UpdateServerClient.FileConsumer;
import zoro.domain.LauncherException;
import zoro.domain.model.Manifest;
import zoro.domain.model.ManifestFile;
import zoro.util.HashUtils;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProtocolTest {
    private FakeServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void v2DownloadsAllFilesAndKeepsStreamAligned() throws Exception {
        server = new FakeServer(2);
        server.put("mods/a.jar", "alpha");
        server.put("mods/b.jar", "beta");
        server.manifestFile("mods/a.jar");
        server.manifestFile("mods/b.jar");
        server.corruptOnce("mods/b.jar");
        server.start();

        try (UpdateClient client = new UpdateClient("127.0.0.1", server.port())) {
            assertEquals(2, client.fetchManifest().protocolVersion);

            Map<String, String> received = new HashMap<>();
            List<String> missing = new ArrayList<>();
            client.fetchFiles(server.manifest().files, new VerifyingConsumer(received, missing));

            assertEquals("alpha", received.get("mods/a.jar"));
            assertEquals("beta", received.get("mods/b.jar"), "битый файл перезапрашивается");
            assertTrue(missing.isEmpty());
            assertTrue(server.requests() >= 2, "после ошибки должен быть повторный запрос");
            assertTrue(server.commands().stream().allMatch(UpdateClient.COMMAND_V2::equals),
                    "клиент v2 должен пользоваться новым обрамлением");
            assertTrue(client.ping(), "поток не должен рассинхронизироваться после повтора");
        }
    }

    @Test
    void v2ReportsFileMissingOnServer() throws Exception {
        server = new FakeServer(2);
        server.put("mods/a.jar", "alpha");
        server.manifestFile("mods/a.jar");
        server.manifestFile("mods/absent.jar");
        server.removeFromServer("mods/absent.jar");
        server.start();

        try (UpdateClient client = new UpdateClient("127.0.0.1", server.port())) {
            Map<String, String> received = new HashMap<>();
            List<String> missing = new CopyOnWriteArrayList<>();
            client.fetchFiles(server.manifest().files, new VerifyingConsumer(received, missing));

            assertEquals("alpha", received.get("mods/a.jar"));
            assertEquals(List.of("mods/absent.jar"), missing);
            assertTrue(client.ping());
        }
    }

    @Test
    void v1LegacyServerStillWorks() throws Exception {
        server = new FakeServer(1);
        server.put("mods/a.jar", "alpha");
        server.put("mods/b.jar", "beta");
        server.manifestFile("mods/a.jar");
        server.manifestFile("mods/b.jar");
        server.start();

        try (UpdateClient client = new UpdateClient("127.0.0.1", server.port())) {
            assertEquals(1, client.fetchManifest().protocolVersion);

            Map<String, String> received = new HashMap<>();
            client.fetchFiles(server.manifest().files, new VerifyingConsumer(received, new ArrayList<>()));

            assertEquals("alpha", received.get("mods/a.jar"));
            assertEquals("beta", received.get("mods/b.jar"));
            assertEquals(List.of(UpdateClient.COMMAND), server.commands(),
                    "legacy-сервер должен получать старую команду");
            assertTrue(client.ping());
        }
    }

    /** Проверяет SHA-256 полученного содержимого и падает, если сервер прислал мусор. */
    private static final class VerifyingConsumer implements FileConsumer {
        private final Map<String, String> received;
        private final List<String> missing;

        VerifyingConsumer(Map<String, String> received, List<String> missing) {
            this.received = received;
            this.missing = missing;
        }

        @Override
        public void accept(ManifestFile file, InputStream content) throws IOException {
            byte[] bytes = content.readAllBytes();
            if (!HashUtils.sha256(bytes).equals(file.sha256)) {
                throw new LauncherException("Хэш не совпал: " + file.path);
            }
            received.put(file.path, new String(bytes, StandardCharsets.UTF_8));
        }

        @Override
        public void missing(ManifestFile file) {
            missing.add(file.path);
        }
    }

    /** Мини-сервер, повторяющий протокол апдейт-сервера (v1 и v2). */
    private static final class FakeServer implements AutoCloseable {
        private final int protocolVersion;
        private final ServerSocket serverSocket;
        private final Map<String, byte[]> contents = new HashMap<>();
        private final List<ManifestFile> files = new ArrayList<>();
        private final List<String> removed = new ArrayList<>();
        private final List<String> corruptOnce = new ArrayList<>();
        private final List<String> requests = new CopyOnWriteArrayList<>();
        private final List<String> commands = new CopyOnWriteArrayList<>();
        private final CountDownLatch finished = new CountDownLatch(1);
        private volatile Thread worker;

        FakeServer(int protocolVersion) throws IOException {
            this.protocolVersion = protocolVersion;
            this.serverSocket = new ServerSocket(0);
        }

        void put(String path, String content) {
            contents.put(path, content.getBytes(StandardCharsets.UTF_8));
        }

        void manifestFile(String path) {
            byte[] bytes = contents.getOrDefault(path, new byte[0]);
            files.add(new ManifestFile(path, bytes.length, HashUtils.sha256(bytes)));
        }

        void removeFromServer(String path) {
            removed.add(path);
        }

        void corruptOnce(String path) {
            corruptOnce.add(path);
        }

        int port() {
            return serverSocket.getLocalPort();
        }

        int requests() {
            return requests.size();
        }

        List<String> commands() {
            return commands;
        }

        Manifest manifest() {
            Manifest manifest = new Manifest();
            manifest.protocolVersion = protocolVersion;
            manifest.packVersion = "test";
            manifest.managedPaths = List.of("mods");
            manifest.files = files;
            return manifest;
        }

        void start() {
            worker = new Thread(this::serve, "fake-update-server");
            worker.setDaemon(true);
            worker.start();
        }

        private void serve() {
            try (Socket socket = serverSocket.accept();
                 DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
                 DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {

                FramedIO.writeFramed(out, new Gson().toJson(manifest()).getBytes(StandardCharsets.UTF_8));
                out.flush();

                while (true) {
                    String command = in.readUTF();
                    if (UpdateClient.COMMAND_PING.equals(command)) {
                        out.writeUTF("~pong");
                        out.flush();
                        continue;
                    }
                    if (!UpdateClient.COMMAND.equals(command) && !UpdateClient.COMMAND_V2.equals(command)) {
                        continue;
                    }
                    commands.add(command);
                    int count = in.readInt();
                    List<String> requested = new ArrayList<>();
                    for (int i = 0; i < count; i++) {
                        requested.add(in.readUTF());
                    }
                    requests.add(String.join(",", requested));
                    sendFiles(out, requested, UpdateClient.COMMAND_V2.equals(command));
                }
            } catch (IOException e) {
                // соединение закрыто клиентом или тест завершён
            } finally {
                finished.countDown();
            }
        }

        private void sendFiles(DataOutputStream out, List<String> requested, boolean framed) throws IOException {
            for (String path : requested) {
                boolean present = !removed.contains(path);
                if (framed) {
                    out.writeBoolean(present);
                }
                if (!present) {
                    continue;
                }
                byte[] bytes = contents.get(path);
                boolean corrupt = corruptOnce.remove(path);
                byte[] payload = corrupt ? "corrupted".getBytes(StandardCharsets.UTF_8) : bytes;
                if (framed) {
                    out.writeLong(payload.length);
                }
                out.write(payload);
            }
            out.flush();
        }

        @Override
        public void close() {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
                // уже закрыт
            }
            if (worker != null) {
                try {
                    finished.await(2, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }
}

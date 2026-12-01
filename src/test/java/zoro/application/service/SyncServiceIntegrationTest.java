package zoro.application.service;

import com.google.gson.Gson;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import zoro.application.CancellationToken;
import zoro.application.ProgressReporter;
import zoro.domain.model.Manifest;
import zoro.domain.model.ManifestFile;
import zoro.domain.model.PackState;
import zoro.domain.model.SyncPlan;
import zoro.domain.policy.PathGuard;
import zoro.infrastructure.fs.JsonStateStore;
import zoro.infrastructure.net.FramedIO;
import zoro.infrastructure.net.UpdateClient;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Сквозная проверка безопасности синхронизации: реальный {@link UpdateClient} + {@link SyncService}
 * + {@link JsonStateStore} против локального сервера, повторяющего протокол NeoForge-сервера.
 */
class SyncServiceIntegrationTest {
    private static final List<String> MANAGED = List.of("mods", "config");

    private FakeUpdateServer server;
    private Path modpack;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void deletesOnlyFilesTheLauncherInstalled(@TempDir Path gameDir) throws Exception {
        modpack = Files.createTempDirectory("modpack");
        write(modpack, "mods/a.jar", "mod A v1");
        write(modpack, "mods/b.jar", "mod B");
        write(modpack, "config/c.toml", "config v1");
        startServer("1.0");

        try (UpdateClient client = new UpdateClient("127.0.0.1", server.port())) {
            SyncService sync = new SyncService(client, new JsonStateStore(gameDir), gameDir);

            Manifest first = sync.fetchServerManifest();
            sync.apply(first, sync.plan(first), ProgressReporter.noop(), new CancellationToken());

            assertEquals("mod A v1", Files.readString(gameDir.resolve("mods/a.jar")));
            assertEquals("mod B", Files.readString(gameDir.resolve("mods/b.jar")));
            assertEquals("config v1", Files.readString(gameDir.resolve("config/c.toml")));

            PackState state = new JsonStateStore(gameDir).load();
            assertEquals(3, state.ownership.size(), "все скачанные файлы попадают в реестр владения");
            assertEquals("1.0", state.appliedPackVersion);

            // Пользователь добавляет свой мод и правит установленный лаунчером файл.
            write(gameDir, "mods/user-mod.jar", "user mod");
            write(gameDir, "mods/a.jar", "mod A v1 (правка пользователя)");

            // На сервере: b.jar убран, d.jar добавлен, c.toml обновлён.
            Files.delete(modpack.resolve("mods/b.jar"));
            write(modpack, "mods/d.jar", "mod D");
            write(modpack, "config/c.toml", "config v2");
            server.setPackVersion("1.1");
            client.close(); // сервер отдаёт манифест при подключении

            Manifest second = sync.fetchServerManifest();
            assertEquals("1.1", second.packVersion);

            SyncPlan plan = sync.plan(second);
            assertEquals(List.of("mods/b.jar"), plan.remove.stream().map(file -> file.path).toList(),
                    "удаляется только то, что ставил лаунчер и что пропало с сервера");
            assertEquals(List.of("mods/d.jar"), plan.install.stream().map(file -> file.path).toList());
            assertEquals(List.of("config/c.toml"), plan.update.stream().map(file -> file.path).toList());
            assertEquals(List.of("mods/a.jar"), plan.conflicts.stream().map(file -> file.path).toList());

            sync.apply(second, plan, ProgressReporter.noop(), new CancellationToken());

            assertFalse(Files.exists(gameDir.resolve("mods/b.jar")), "убранный с сервера мод удаляется");
            assertTrue(Files.exists(gameDir.resolve("mods/user-mod.jar")), "мод пользователя не удаляется");
            assertEquals("mod A v1 (правка пользователя)", Files.readString(gameDir.resolve("mods/a.jar")),
                    "правка пользователя не перезаписывается");
            assertEquals("mod D", Files.readString(gameDir.resolve("mods/d.jar")));
            assertEquals("config v2", Files.readString(gameDir.resolve("config/c.toml")));

            PackState updated = new JsonStateStore(gameDir).load();
            assertEquals("1.1", updated.appliedPackVersion);
            assertFalse(updated.ownership.containsKey("mods/b.jar"));
            assertNotNull(updated.ownership.get("mods/d.jar"));
        }
    }

    @Test
    void protectedModSurvivesServerRemoval(@TempDir Path gameDir) throws Exception {
        modpack = Files.createTempDirectory("modpack");
        write(modpack, "mods/keep.jar", "keep me");
        write(modpack, "mods/gone.jar", "gone");
        startServer("1.0");

        try (UpdateClient client = new UpdateClient("127.0.0.1", server.port())) {
            JsonStateStore store = new JsonStateStore(gameDir);
            SyncService sync = new SyncService(client, store, gameDir);

            Manifest first = sync.fetchServerManifest();
            sync.apply(first, sync.plan(first), ProgressReporter.noop(), new CancellationToken());

            new ModCatalogService(store, gameDir).setProtected("mods/keep.jar", true);

            Files.delete(modpack.resolve("mods/keep.jar"));
            Files.delete(modpack.resolve("mods/gone.jar"));
            server.setPackVersion("1.1");
            client.close();

            Manifest second = sync.fetchServerManifest();
            SyncPlan plan = sync.plan(second);
            assertEquals(List.of("mods/gone.jar"), plan.remove.stream().map(file -> file.path).toList());
            assertEquals(List.of("mods/keep.jar"), plan.protectedFiles.stream().map(file -> file.path).toList());

            sync.apply(second, plan, ProgressReporter.noop(), new CancellationToken());

            assertFalse(Files.exists(gameDir.resolve("mods/gone.jar")));
            assertTrue(Files.exists(gameDir.resolve("mods/keep.jar")), "защищённый мод не удаляется");
        }
    }

    private void startServer(String packVersion) throws IOException {
        server = new FakeUpdateServer(modpack, MANAGED, packVersion);
        server.start();
    }

    private static void write(Path root, String relative, String content) throws IOException {
        Path target = PathGuard.resolveInRoot(root, relative);
        Files.createDirectories(target.getParent());
        Files.writeString(target, content);
    }

    /** Локальный сервер обновлений, повторяющий поведение NeoForge-сервера (протокол v2). */
    private static final class FakeUpdateServer implements AutoCloseable {
        private final Path modpack;
        private final List<String> managedPaths;
        private volatile String packVersion;
        private final ServerSocket serverSocket;        private final List<Socket> sockets = new CopyOnWriteArrayList<>();
        private final List<Thread> threads = new CopyOnWriteArrayList<>();

        FakeUpdateServer(Path modpack, List<String> managedPaths, String packVersion) throws IOException {
            this.modpack = modpack;
            this.managedPaths = managedPaths;
            this.packVersion = packVersion;
            this.serverSocket = new ServerSocket(0);
        }

        int port() {
            return serverSocket.getLocalPort();
        }

        void setPackVersion(String value) {
            this.packVersion = value;
        }

        void start() {
            Thread acceptor = new Thread(this::acceptLoop, "fake-update-server");
            acceptor.setDaemon(true);
            threads.add(acceptor);
            acceptor.start();
        }

        private void acceptLoop() {
            while (!serverSocket.isClosed()) {
                try {
                    Socket socket = serverSocket.accept();
                    sockets.add(socket);
                    Thread handler = new Thread(() -> handle(socket), "fake-client-handler");
                    handler.setDaemon(true);
                    threads.add(handler);
                    handler.start();
                } catch (IOException e) {
                    return;
                }
            }
        }

        private void handle(Socket socket) {
            try (Socket ignored = socket;
                 DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
                 DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {

                FramedIO.writeFramed(out, new Gson().toJson(manifest()).getBytes(StandardCharsets.UTF_8));
                out.flush();

                while (!socket.isClosed()) {
                    String command = in.readUTF();
                    if (UpdateClient.COMMAND_PING.equals(command)) {
                        out.writeUTF("~pong");
                        out.flush();
                        continue;
                    }
                    if (!UpdateClient.COMMAND_V2.equals(command)) {
                        return;
                    }
                    int count = in.readInt();
                    for (int i = 0; i < count; i++) {
                        sendFile(out, in.readUTF());
                    }
                    out.flush();
                }
            } catch (IOException ignored) {
                // клиент закрыл соединение
            }
        }

        private void sendFile(DataOutputStream out, String relative) throws IOException {
            Path root = modpack.toAbsolutePath().normalize();
            Path file = root.resolve(relative).normalize();
            boolean present = file.startsWith(root) && Files.isRegularFile(file);
            out.writeBoolean(present);
            if (!present) {
                return;
            }
            byte[] bytes = Files.readAllBytes(file);
            out.writeLong(bytes.length);
            out.write(bytes);
        }

        private Manifest manifest() throws IOException {
            Manifest manifest = new Manifest();
            manifest.protocolVersion = 2;
            manifest.packVersion = packVersion;
            manifest.loaderVersion = "2.3(neo)";
            manifest.forgeVersionId = "neoforge-test";
            manifest.vanillaVersionId = "1.21.1";
            manifest.managedPaths = managedPaths;

            List<ManifestFile> list = new ArrayList<>();
            try (var stream = Files.walk(modpack)) {
                for (Path path : stream.filter(Files::isRegularFile).toList()) {
                    byte[] bytes = Files.readAllBytes(path);
                    list.add(new ManifestFile(
                            modpack.relativize(path).toString().replace('\\', '/'),
                            bytes.length,
                            HashUtils.sha256(bytes)));
                }
            }
            manifest.files = list;
            return manifest;
        }

        @Override
        public void close() {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
                // уже закрыт
            }
            for (Socket socket : sockets) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                    // уже закрыт
                }
            }
            for (Thread thread : threads) {
                try {
                    thread.join(1000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }
}

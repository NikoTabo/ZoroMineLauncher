package zoro.infrastructure.net;

import com.google.gson.Gson;
import zoro.application.ports.UpdateServerClient;
import zoro.domain.LauncherException;
import zoro.domain.model.Manifest;
import zoro.domain.model.ManifestFile;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.List;

/**
 * TCP-клиент сервера обновлений. Поддерживает протокол v2 (framed) с откатом к legacy v1,
 * если сервер не сообщил {@code protocolVersion}.
 */
public class UpdateClient implements UpdateServerClient {
    public static final String COMMAND = "~get_modpack";
    public static final String COMMAND_V2 = "~get_modpack_v2";
    public static final String COMMAND_PING = "~ping";
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int MANIFEST_TIMEOUT_MS = 10000;
    private static final int TRANSFER_TIMEOUT_MS = 30000;

    private final String host;
    private final int port;
    private final Gson gson = new Gson();

    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private Manifest serverManifest;

    public UpdateClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    @Override
    public synchronized Manifest fetchManifest() throws IOException {
        ensureConnected();
        return serverManifest;
    }

    public synchronized int protocolVersion() {
        return serverManifest != null ? serverManifest.protocolVersion : 1;
    }

    @Override
    public synchronized void fetchFiles(List<ManifestFile> files, FileConsumer consumer) throws IOException {
        if (files.isEmpty()) {
            return;
        }
        ensureConnected();
        socket.setSoTimeout(TRANSFER_TIMEOUT_MS);
        try {
            if (serverManifest.protocolVersion >= 2) {
                ProtocolV2.fetch(in, this::sendRequest, files, consumer);
            } else {
                ProtocolV1.fetch(in, this::sendRequest, files, consumer);
            }
        } finally {
            if (socket != null && !socket.isClosed()) {
                socket.setSoTimeout(0);
            }
        }
    }

    @Override
    public synchronized boolean ping() throws IOException {
        ensureConnected();
        out.writeUTF(COMMAND_PING);
        out.flush();
        return "~pong".equals(in.readUTF());
    }

    @Override
    public synchronized void close() {
        closeQuietly();
    }

    private void ensureConnected() throws IOException {
        if (isAlive()) {
            return;
        }
        closeQuietly();

        // Публикуем сокет в поле только после успешного рукопожатия: иначе неудачная попытка
        // оставляла бы «мёртвый» сокет, который следующие вызовы принимали за живое соединение.
        Socket candidate = new Socket();
        DataInputStream candidateIn = null;
        DataOutputStream candidateOut = null;
        try {
            candidate.connect(new java.net.InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            candidateIn = new DataInputStream(new BufferedInputStream(candidate.getInputStream()));
            candidateOut = new DataOutputStream(new BufferedOutputStream(candidate.getOutputStream()));
            candidate.setSoTimeout(MANIFEST_TIMEOUT_MS);
            Manifest manifest = readManifest(candidateIn);
            candidate.setSoTimeout(0);

            socket = candidate;
            in = candidateIn;
            out = candidateOut;
            serverManifest = manifest;
        } catch (IOException e) {
            closeQuietly(candidate, candidateIn, candidateOut);
            throw e;
        }
    }

    private boolean isAlive() {
        return socket != null && socket.isConnected() && !socket.isClosed() && serverManifest != null;
    }

    private Manifest readManifest(DataInputStream source) throws IOException {
        String json = FramedIO.readFramedUtf8(source);
        Manifest manifest = gson.fromJson(json, Manifest.class);
        if (manifest == null) {
            throw new IOException("Пустой манифест от сервера");
        }
        if (manifest.protocolVersion <= 0) {
            manifest.protocolVersion = 1;
        }
        return manifest;
    }

    private void sendRequest(List<ManifestFile> files) throws IOException {
        // Команда сама выбирает обрамление, поэтому старые серверы продолжают работать.
        out.writeUTF(protocolVersion() >= 2 ? COMMAND_V2 : COMMAND);
        out.writeInt(files.size());
        for (ManifestFile file : files) {
            out.writeUTF(file.path);
        }
        out.flush();
    }

    private void closeQuietly() {
        closeQuietly(socket, in, out);
        socket = null;
        in = null;
        out = null;
    }

    private static void closeQuietly(Socket socket, Closeable... streams) {
        for (Closeable stream : streams) {
            try {
                if (stream != null) {
                    stream.close();
                }
            } catch (IOException ignored) {
                // закрытие не критично
            }
        }
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
            // закрытие не критично
        }
    }

    public static void requireConnected(UpdateServerClient client) {
        if (client == null) {
            throw new LauncherException("Нет соединения с сервером обновлений");
        }
    }
}

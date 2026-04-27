package zoro.client;

import javafx.application.Platform;
import zoro.AppState;
import zoro.utils.ManifestUtils;
import zoro.utils.network.ManifestLoader;
import zoro.utils.ModPackDeleter;
import zoro.utils.network.ModPackDownloader;
import zoro.config.Settings;

import java.io.*;
import java.net.Socket;

public class Client {
    private final Socket socket;
    // Объявляем потоки как поля класса, чтобы использовать их везде
    private final DataInputStream dis;
    private final DataOutputStream dos;

    private static Client client;
    private Manifest serverManifest;
    private Manifest clientManifest;

    public static Client getClient() throws IOException {
        if (client == null || client.socket.isClosed()) {
            reconnect();
        }
        return client;
    }

    public static Client getInstance() {
        return client;
    }

    private Client() throws IOException {
        socket = new Socket(Settings.getServerIP(), Settings.getPort());

        this.dis = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        this.dos = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));

        socket.setSoTimeout(10000);
        this.serverManifest = ManifestLoader.getManifest(dis);
        socket.setSoTimeout(0);
        try {
            this.clientManifest = ManifestUtils.getManifest(Settings.getPathToMinecraftFolder());
        } catch (IOException e) {
            this.clientManifest = ManifestUtils.createManifest(Settings.getPathToMinecraftFolder());
        }

        Platform.runLater(() -> AppState.setStatus(AppState.Status.CONNECTED));
    }

    public Manifest getServerManifest() {
        return serverManifest;
    }

    public Manifest getClientManifest() {
        return clientManifest;
    }

    public void setClientManifest(Manifest clientManifest) {
        this.clientManifest = clientManifest;
    }

    public void socketClose() {
        Platform.runLater(() -> AppState.setStatus(AppState.Status.DISCONNECTED));
        try {
            // Закрываем потоки и сокет
            if (dis != null) dis.close();
            if (dos != null) dos.close();
            if (socket != null) socket.close();
        } catch (IOException ignored) {
        }
    }

    private static void reconnect() throws IOException {
        if (client != null) {
            client.socketClose();
        }
        client = new Client();
    }

    public boolean checkConnection() throws IOException {
        // Используем уже созданные потоки dis/dos
        dos.writeUTF("~ping");
        dos.flush();
        return dis.readUTF().equals("~pong");
    }

    public void setStopFlag() {
        ModPackDeleter.setStopFlag();
        ModPackDownloader.setStopFlag();

        try {
            handleCancel();
        } catch (IOException ignore) {}
    }

    public void installProcess() throws IOException {
        socket.setSoTimeout(30000);
        clientManifest.files = ManifestUtils.generateFilesInfo(Settings.getPathToMinecraftFolder());
        if (!ModPackDownloader.download(dis, dos, serverManifest, clientManifest, Settings.getPathToMinecraftFolder()))
            return;
        clientManifest.managedPaths = serverManifest.managedPaths;
        clientManifest.packVersion = serverManifest.packVersion;
        clientManifest.forgeVersionId = serverManifest.forgeVersionId;
        clientManifest.vanillaVersionId = serverManifest.vanillaVersionId;
        if (!ModPackDeleter.delete(serverManifest, clientManifest, Settings.getPathToMinecraftFolder()))
            return;
        ManifestUtils.setManifest(Settings.getPathToMinecraftFolder(), clientManifest);
        socket.setSoTimeout(0);
    }

    private void handleCancel() throws IOException {
        socket.setSoTimeout(0);
        Platform.runLater(() -> AppState.setStatus(AppState.Status.FINISHED));
        reconnect();
    }
}
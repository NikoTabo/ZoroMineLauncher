package zoro.client;

import zoro.AppState;
import zoro.config.Settings;
import zoro.exceptions.FileTransferException;

import java.io.*;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.file.Path;
import java.nio.file.Paths;

public class Client {
    private final Socket socket;
    private static Client client;
    private static String version;
    private boolean stopFlag;

    private Client() throws IOException {
        socket = new Socket(Settings.getServerIP(), Settings.getPort());
        DataInputStream dis = new DataInputStream(socket.getInputStream());
        version = dis.readUTF();
        stopFlag = true;
        AppState.setStatus(AppState.Status.CONNECTED);
    }

    public static String getVersion() {
        return version;
    }

    public static Client getClient() throws IOException {
        if (client == null || client.socket.isClosed()) {
            reconnect();
        }
        return client;
    }

    public static Client getInstance(){
        return client;
    }

    public void socketClose() {
        AppState.setStatus(AppState.Status.DISCONNECTED);
        try {
            socket.close();
        } catch (IOException ignored) {}
    }

    private static void reconnect() throws IOException {
        if (client != null) {
            client.socketClose();
        }
        client = new Client();
    }

    public boolean checkConnection() throws IOException {
        DataInputStream dis = new DataInputStream(socket.getInputStream());
        DataOutputStream dos = new DataOutputStream((socket.getOutputStream()));
        dos.writeUTF("~ping");
        dos.flush();
        return dis.readUTF().equals("~pong");
    }

    public void getMods() throws IOException, FileTransferException {
        download("~get_mods", Paths.get(Settings.getPathToMinecraftFolder() + "/mods"), false);
    }

    public void getBuild() throws IOException, FileTransferException {
        download("~get_mod_build", Paths.get(String.valueOf(Settings.getPathToMinecraftFolder())), true);
    }

    public void setStopFlag(){
        stopFlag = false;
    }

    private void download(String message, Path path, boolean mode) throws SocketTimeoutException, IOException {
        DataInputStream dis = new DataInputStream(socket.getInputStream());
        DataOutputStream dos = new DataOutputStream(socket.getOutputStream());
        dos.writeUTF(message);
        socket.setSoTimeout(30000);

        AppState.setStatus(AppState.Status.DOWNLOADING);
        Installer installer = new Installer(path);

        int countFiles = dis.readInt();
        double progressStep = (double) 1 / countFiles;

        for (int i = 0; i < countFiles && stopFlag; i++){
            String relativePath = dis.readUTF();
            if (installer.shouldInstall(relativePath) || mode){
                dos.writeUTF("~yep");
                long size = dis.readLong();

                File outFile = new File(String.valueOf(path), relativePath);
                outFile.getParentFile().mkdirs();

                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    byte[] buffer = new byte[4096];
                    long remaining = size;

                    while (remaining > 0) {
                        int read = dis.read(buffer, 0, (int)Math.min(buffer.length, remaining));
                        if (read == -1) throw new EOFException("Unexpected end of stream");
                        fos.write(buffer, 0, read);
                        remaining -= read;
                    }
                }
            }
            else {
                dos.writeUTF("~no");
            }
            AppState.setProgress(AppState.getProgress() + progressStep);
        }
        if (!stopFlag){
            dis.readUTF();
            dos.writeUTF("~cancel");
        }
        dos.flush();
        installer.deleteRecursively(new File(String.valueOf(path)));
        socket.setSoTimeout(0);
        stopFlag = true;
        AppState.setStatus(AppState.Status.FINISHED);
    }
}

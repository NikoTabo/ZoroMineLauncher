package zoro.client;

import zoro.AppState;
import zoro.config.Settings;
import zoro.exceptions.FileTransferException;

import java.io.*;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public class Client {
    private final Socket socket;
    // Объявляем потоки как поля класса, чтобы использовать их везде
    private final DataInputStream dis;
    private final DataOutputStream dos;

    private static Client client;
    private static String version;
    private boolean stopFlag;

    private Client() throws IOException {
        socket = new Socket(Settings.getServerIP(), Settings.getPort());

        // ВАЖНО: Включаем буферизацию сразу при подключении.
        // Это ускоряет чтение/запись в десятки раз.
        this.dis = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        this.dos = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));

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
            // Закрываем потоки и сокет
            if (dis != null) dis.close();
            if (dos != null) dos.close();
            if (socket != null) socket.close();
        } catch (IOException ignored) {}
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

    public void getMods() throws IOException, FileTransferException {
        // mode=false, значит доверяем Installer'у проверку (качать только если отличается)
        download("~get_mods", Paths.get(Settings.getPathToMinecraftFolder() + "/mods"));
    }

    public void getBuild() throws IOException, FileTransferException {
        download("~get_mod_build", Paths.get(String.valueOf(Settings.getPathToMinecraftFolder())));
    }

    public void setStopFlag(){
        stopFlag = false;
    }

    // Метод полностью переписан под быстрый протокол
    private void download(String message, Path path) throws SocketTimeoutException, IOException {
        dos.writeUTF(message);
        dos.flush();
        socket.setSoTimeout(30000);

        AppState.setStatus(AppState.Status.DOWNLOADING);
        Installer installer = new Installer(path);

        // 1. Получаем полный список файлов от сервера
        int totalServerFiles = dis.readInt();
        List<FileInfo> filesToDownload = new ArrayList<>();

        // Этот цикл просто читает метаданные (очень быстро)
        for (int i = 0; i < totalServerFiles; i++) {
            if (!stopFlag) break;

            String relativePath = dis.readUTF();
            long size = dis.readLong();

            // Installer проверяет:
            // 1. Есть ли файл у нас (чтобы не удалить его потом)
            // 2. Совпадает ли размер (нужно ли качать заново)
            if (installer.checkAndMark(relativePath, size)) {
                filesToDownload.add(new FileInfo(relativePath, size));
            }
        }

        // Если нажали отмену на этапе получения списка
        if (!stopFlag) {
            handleCancel(installer, path);
            return;
        }

        // 2. Отправляем серверу список того, что нам нужно
        dos.writeInt(filesToDownload.size());
        for (FileInfo info : filesToDownload) {
            dos.writeUTF(info.path);
        }
        dos.flush(); // Важно отправить пакет сразу

        // 3. Скачиваем файлы сплошным потоком
        byte[] buffer = new byte[8192]; // Увеличили буфер до 8KB
        double progressStep = filesToDownload.isEmpty() ? 1 : (double) 1 / filesToDownload.size();

        for (FileInfo info : filesToDownload) {
            if (!stopFlag) break; // Если отменили во время загрузки

            File outFile = new File(path.toFile(), info.path);
            outFile.getParentFile().mkdirs();

            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                long remaining = info.size;
                while (remaining > 0) {
                    // Читаем ровно столько, сколько осталось у текущего файла
                    int bytesToRead = (int) Math.min(buffer.length, remaining);

                    // ВАЖНО: Читаем из dis (который буферизирован), а не напрямую из socket
                    int read = dis.read(buffer, 0, bytesToRead);
                    if (read == -1) throw new EOFException("Unexpected end of stream");

                    fos.write(buffer, 0, read);
                    remaining -= read;
                }
            }
            AppState.setProgress(AppState.getProgress() + progressStep);
        }

        if (stopFlag){
            // 4. Очистка мусора (удаляем файлы, которых нет на сервере)
            installer.deleteExtras();
        } else {
            handleCancel(installer, path);
        }

        socket.setSoTimeout(0);
        stopFlag = true; // Сбрасываем флаг для следующего раза
        AppState.setStatus(AppState.Status.FINISHED);
    }

    private void handleCancel(Installer installer, Path path) throws IOException {
        // Логика при отмене: просто прерываемся.
        // Можно отправить серверу уведомление, но так как потоки рассинхронены,
        // проще переподключиться в следующий раз.
        // Но для чистоты эксперимента можно почистить мусор даже при отмене, если нужно.
        // installer.deleteRecursively(path.toFile()); // <-- Ваша старая логика удаляла всё. Оставил закомментированным, решайте сами.
        socket.setSoTimeout(0);
        stopFlag = true;
        AppState.setStatus(AppState.Status.FINISHED); // Или статус CANCELLED

        // Принудительно закрываем соединение, чтобы сбросить состояние потоков
        socketClose();
    }

    // Вспомогательный класс для хранения пары путь-размер
    private static class FileInfo {
        String path;
        long size;
        public FileInfo(String path, long size) {
            this.path = path;
            this.size = size;
        }
    }
}
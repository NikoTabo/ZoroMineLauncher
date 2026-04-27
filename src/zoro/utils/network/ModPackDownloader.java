package zoro.utils.network;

import javafx.application.Platform;
import zoro.AppState;
import zoro.client.Client;
import zoro.client.Manifest;
import zoro.utils.HashUtils;

import java.io.*;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ModPackDownloader {
    private static boolean STOP_FLAG = false;

    public static boolean download(DataInputStream dis,
                                DataOutputStream dos,
                                Manifest serverManifest,
                                Manifest clientManifest,
                                Path minecraftPath) throws IOException {
        Platform.runLater(() -> AppState.setStatus(AppState.Status.DOWNLOADING));
        dos.writeUTF("~get_modpack");
        dos.flush();

        List<Manifest.ManifestFile> modList = listGenerator(serverManifest, clientManifest);

        // Отправляем серверу список того, что нам нужно
        dos.writeInt(modList.size());
        for (Manifest.ManifestFile mod : modList) {
            dos.writeUTF(mod.path);
        }
        dos.flush();

        // Скачиваем файлы сплошным потоком
        byte[] buffer = new byte[8192];
        double progressStep = modList.isEmpty() ? 1 : (double) 1 / modList.size();

        for (Manifest.ManifestFile info : modList) {
            if (STOP_FLAG) break;

            File outFile = new File(minecraftPath.toFile(), info.path);
            outFile.getParentFile().mkdirs();

            boolean correct = false;
            while (!correct) {  // повторяем до успешной загрузки
                File tmpFile = new File(outFile.getAbsolutePath() + ".tmp");

                try (FileOutputStream fos = new FileOutputStream(tmpFile)) {
                    long remaining = info.size;
                    while (remaining > 0) {
                        int bytesToRead = (int) Math.min(buffer.length, remaining);
                        int read = dis.read(buffer, 0, bytesToRead);
                        if (read == -1) throw new EOFException("Unexpected end of stream");
                        fos.write(buffer, 0, read);
                        remaining -= read;
                    }
                }

                // Считаем SHA-256 tmp-файла
                String hash = HashUtils.sha256(tmpFile);
                if (hash.equals(info.sha256)) {
                    // Всё верно → переименовываем в основной файл
                    if (outFile.exists()) outFile.delete();
                    tmpFile.renameTo(outFile);
                    correct = true;
                } else {
                    System.err.println("Хэш не совпадает для " + info.path + ", повторная загрузка...");
                    tmpFile.delete();
                }
            }
            clientManifest.files.add(new Manifest.ManifestFile(info.path, info.size, info.sha256));
            AppState.setProgress(AppState.getProgress() + progressStep);
        }

        boolean result =  false;
        if (STOP_FLAG) Platform.runLater(() -> AppState.setStatus(AppState.Status.CANCELED));
        else {
            Platform.runLater(() -> AppState.setStatus(AppState.Status.FINISHED));
            result = true;
        }
        resetStopFlag();
        return result;
    }

    public static void setStopFlag() {
        STOP_FLAG = true;
    }

    public static void resetStopFlag() {
        STOP_FLAG = false;
    }

    private static List<Manifest.ManifestFile> listGenerator(
            Manifest serverManifest,
            Manifest clientManifest
    ) {
        List<Manifest.ManifestFile> result = new ArrayList<>();

        Map<String, Manifest.ManifestFile> clientFiles = new HashMap<>();
        for (Manifest.ManifestFile file : clientManifest.files) {
            clientFiles.put(file.path, file);
        }

        for (Manifest.ManifestFile serverFile : serverManifest.files) {
            Manifest.ManifestFile clientFile =
                    clientFiles.get(serverFile.path);

            if (clientFile == null) {
                // файла нет у клиента → скачать
                result.add(serverFile);
                continue;
            }

            if (!serverFile.sha256.equals(clientFile.sha256)
                    && isInManagedPath(Paths.get(serverFile.path), serverManifest.managedPaths)) {
                // файл есть, но отличается → обновить
                result.add(serverFile);
            }
        }

        return result;
    }

    public static boolean isInManagedPath(Path filePath,
                                          List<String> managedPaths
    ) {
        // первый сегмент пути (mods, config, saves и т.д.)
        String topLevelDir = filePath.getName(0).toString();

        for (String managed : managedPaths) {
            if (topLevelDir.equals(managed)) {
                return true;
            }
        }

        return false;
    }
}

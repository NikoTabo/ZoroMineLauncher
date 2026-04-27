package zoro.utils;

import javafx.application.Platform;
import zoro.AppState;
import zoro.client.Manifest;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

public class ModPackDeleter {
    private static boolean STOP_FLAG = false;

    public static boolean delete(
            Manifest serverManifest,
            Manifest clientManifest,
            Path minecraftPath
    ) {
        Platform.runLater(() -> AppState.setStatus(AppState.Status.DELETING));

        // Карта файлов сервера
        Map<String, Manifest.ManifestFile> serverFiles = new HashMap<>();
        for (Manifest.ManifestFile file : serverManifest.files) {
            serverFiles.put(file.path, file);
        }

        // Определяем, что будем удалять
        List<Manifest.ManifestFile> filesToDelete = new ArrayList<>();

        for (Manifest.ManifestFile clientFile : clientManifest.files) {
            if (!serverFiles.containsKey(clientFile.path)
                    && isInManagedPath(Paths.get(clientFile.path), clientManifest.managedPaths)) {
                filesToDelete.add(clientFile);
            }
        }

        int total = filesToDelete.size();
        if (total == 0) {
            AppState.setProgress(1.0);
            Platform.runLater(() -> AppState.setStatus(AppState.Status.FINISHED));
            return true;
        }

        double step = 1.0 / total;
        double progress = 0;

        // Удаляем файлы и чистим манифест
        Iterator<Manifest.ManifestFile> iter = clientManifest.files.iterator();

        while (iter.hasNext()) {
            if (STOP_FLAG) break;

            Manifest.ManifestFile clientFile = iter.next();

            if (filesToDelete.contains(clientFile)) {

                File file = new File(minecraftPath.toFile(), clientFile.path);

                if (file.exists()) {
                    file.delete();
                    deleteParentDirsIfEmpty(file, minecraftPath);
                }

                iter.remove(); // 🔥 удаляем запись из манифеста

                progress += step;
                AppState.setProgress(Math.min(progress, 1.0));
            }
        }

        boolean result = false;
        if (STOP_FLAG) {
            Platform.runLater(() -> AppState.setStatus(AppState.Status.CANCELED));
        } else {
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

    private static void deleteParentDirsIfEmpty(File file, Path rootPath) {
        File parent = file.getParentFile();
        while (parent != null && !parent.equals(rootPath.toFile()) && parent.list().length == 0) {
            parent.delete();
            parent = parent.getParentFile();
        }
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

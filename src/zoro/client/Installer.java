package zoro.client;

import zoro.config.Settings;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;

public class Installer {
    // Храним относительный путь -> можно ли удалять (true = удалить, false = оставить)
    private final HashMap<String, Boolean> localFilesMap;
    private final Path rootPath;

    public Installer(Path path) {
        this.rootPath = path;
        this.localFilesMap = new HashMap<>();
        ArrayList<String> exceptionList = new ArrayList<>();
        try {
            exceptionList = Settings.getModExceptionList(); // Ваши исключения
        } catch (IOException ignored) {}

        File root = path.toFile();
        if (root.exists()) {
            collectLocalFiles(root, root, exceptionList);
        }
    }

    // Собираем файлы с относительными путями
    private void collectLocalFiles(File rootDir, File currentDir, ArrayList<String> exceptionList) {
        if (currentDir.isDirectory()) {
            File[] children = currentDir.listFiles();
            if (children != null) {
                for (File child : children) {
                    collectLocalFiles(rootDir, child, exceptionList);
                }
            }
        } else {
            // Получаем путь относительно корня папки (например "config/create.toml")
            String relativePath = rootDir.toPath().relativize(currentDir.toPath()).toString().replace("\\", "/");
            String fileName = currentDir.getName();

            // Если файл в списке исключений - сразу ставим false (не удалять)
            // Иначе true (кандидат на удаление, если сервер не подтвердит его наличие)
            boolean canDelete = !exceptionList.contains(fileName);
            localFilesMap.put(relativePath, canDelete);
        }
    }

    public boolean checkAndMark(String serverRelativePath, long serverSize) {
        // Приводим слэши к единому виду
        String pathKey = serverRelativePath.replace("\\", "/");

        boolean existsLocally = localFilesMap.containsKey(pathKey);

        // ГЛАВНОЕ: Раз сервер прислал этот файл, удалять его нельзя!
        // Обновляем значение в мапе на false
        if (existsLocally) {
            localFilesMap.put(pathKey, false);
        }

        if (!existsLocally) {
            return true; // Файла нет -> качаем
        }

        // Файл есть, проверим размер (чтобы обновить конфиги, если они изменились)
        File localFile = new File(rootPath.toFile(), pathKey);
        if (localFile.length() != serverSize) {
            return true; // Размер отличается -> качаем (обновляем)
        }

        return false; // Файл есть и размер совпадает -> пропускаем
    }

    // Удаляет всё, что осталось помеченным как true
    public void deleteExtras() {
        File root = rootPath.toFile();
        cleanupRecursively(root, root);
    }

    private void cleanupRecursively(File rootDir, File currentFile) {
        if (currentFile.isDirectory()) {
            File[] children = currentFile.listFiles();
            if (children != null) {
                for (File child : children) {
                    cleanupRecursively(rootDir, child);
                }
            }
            // Удаляем пустые папки
            if (currentFile.listFiles() != null && currentFile.listFiles().length == 0 && !currentFile.equals(rootDir)) {
                currentFile.delete();
            }
        } else {
            String relativePath = rootDir.toPath().relativize(currentFile.toPath()).toString().replace("\\", "/");
            // Если в мапе остался true - значит сервера такого файла нет -> удаляем
            if (Boolean.TRUE.equals(localFilesMap.get(relativePath))) {
                System.out.println("Deleting obsolete file: " + relativePath);
                currentFile.delete();
            }
        }
    }
}
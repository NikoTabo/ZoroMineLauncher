package zoro.client;

import zoro.config.Settings;

import java.io.*;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;

public class Installer {
    private final HashMap<String, Boolean> fileDelList;

    public Installer(Path path) {
        fileDelList = new HashMap<>();
        ArrayList<String> fileList = new ArrayList<>();
        try {
            fileList = Settings.getModExceptionList();
        } catch (IOException ingore) {
        }

        File root = path.toFile();
        if (root.exists()) {
            collectFileNames(root, fileList);
        }
    }

    private void collectFileNames(File dir, ArrayList<String> exceptionList) {
        if (dir.isDirectory()) {
            File[] children = dir.listFiles();
            if (children != null) {
                for (File child : children) {
                    collectFileNames(child, exceptionList);
                }
            }
        } else {
            String name = dir.getName();
            fileDelList.put(name, !exceptionList.contains(name));
        }
    }

    public boolean shouldInstall(String path) {
        String fileName = Path.of(path).getFileName().toString();
        boolean result = !fileDelList.containsKey(fileName);
        fileDelList.put(fileName, false);
        return result;
    }

    public void deleteRecursively(File fileOrDir) {
        if (fileOrDir.isDirectory()) {
            File[] children = fileOrDir.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        } else if (Boolean.TRUE.equals(fileDelList.get(fileOrDir.getName()))) {
            fileOrDir.delete();
            fileDelList.remove(fileOrDir.getName());
        }
    }
}
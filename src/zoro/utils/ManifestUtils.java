package zoro.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import javafx.application.Platform;
import zoro.AppState;
import zoro.client.Manifest;
import zoro.config.Settings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class ManifestUtils {
    public static Manifest getManifest(Path path) throws IOException {
        Manifest manifest = null;
        try {
            if (!Files.exists(path)) {
                throw new IOException("Манифест не найден: " + path);
            }

            // Читаем весь файл в строку
            String json = Files.readString(Path.of(path + "\\manifest.json"));

            // Создаём Gson
            Gson gson = new GsonBuilder().setPrettyPrinting().create();

            // Десериализуем в объект Manifest
            manifest = gson.fromJson(json, Manifest.class);

            if (manifest == null) {
                throw new IOException("Не удалось десериализовать манифест: " + path);
            }
        } catch (IOException e) {
            throw new IOException("Не найден манифест: " + e);
        }

        return manifest;
    }

    public static void setManifest(Path path, Manifest manifest) throws IOException {
        // Гарантируем, что папка существует
        Files.createDirectories(path);

        Gson gson = new GsonBuilder()
                .setPrettyPrinting()
                .create();

        String json = gson.toJson(manifest);

        Files.writeString(Path.of(path + "\\manifest.json"), json);
    }

    public static ArrayList<Manifest.ManifestFile> generateFilesInfo(Path rootDir) throws IOException {
        Platform.runLater(() -> AppState.setStatus(AppState.Status.READING));

        List<Path> allFiles;
        try (var stream = Files.walk(rootDir)) {
            allFiles = stream.filter(Files::isRegularFile).toList();
        }

        // Создаём потоковую обработку параллельно
        return allFiles.parallelStream().map(path -> {
            try {
                Manifest.ManifestFile file = new Manifest.ManifestFile();
                file.path = rootDir.relativize(path).toString().replace('\\', '/');
                file.size = Files.size(path);
                file.sha256 = HashUtils.sha256(path.toFile()); // параллельно
                return file;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).collect(Collectors.toCollection(ArrayList::new));
    }


    public static Manifest createManifest(Path rootDir) throws IOException {
        Files.createDirectories(rootDir);
        Manifest manifest = new Manifest();
        manifest.packVersion = "Скорее установите версию)";
        manifest.forgeVersionId = "Укажите forge";
        manifest.vanillaVersionId = "Укажите версию майнкрафта";
        manifest.managedPaths = new ArrayList<>();
        manifest.loaderVersion = Settings.getLauncherVersion();
        manifest.files = generateFilesInfo(rootDir);
        setManifest(rootDir, manifest);
        return manifest;
    }
}

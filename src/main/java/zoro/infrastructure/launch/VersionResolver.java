package zoro.infrastructure.launch;

import com.google.gson.Gson;
import zoro.domain.LauncherException;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

/**
 * Загружает version-JSON и сливает цепочку {@code inheritsFrom} (loader → vanilla) в одну версию.
 * Один и тот же алгоритм работает для Forge 1.20.1 и NeoForge 1.21.1.
 */
public class VersionResolver {
    private static final int MAX_DEPTH = 16;

    private final Path versionsDir;
    private final Gson gson = new Gson();

    public VersionResolver(Path versionsDir) {
        this.versionsDir = versionsDir;
    }

    public ResolvedVersion resolve(String versionId) throws IOException {
        LinkedList<VersionJson> chain = new LinkedList<>(); // в итоге: parent..child
        String current = versionId;
        for (int depth = 0; current != null && depth < MAX_DEPTH; depth++) {
            VersionJson version = load(current);
            chain.addFirst(version);
            current = version.inheritsFrom;
        }

        ResolvedVersion resolved = new ResolvedVersion();
        Map<String, VersionJson.Library> libraries = new LinkedHashMap<>();
        List<Object> jvm = new ArrayList<>();
        List<Object> game = new ArrayList<>();

        for (VersionJson version : chain) {
            if (version.mainClass != null) {
                resolved.mainClass = version.mainClass;
            }
            if (version.assets != null) {
                resolved.assetIndex = version.assets;
            }
            if (version.assetIndex != null && version.assetIndex.id != null) {
                resolved.assetIndex = version.assetIndex.id;
            }
            if (version.minecraftArguments != null) {
                resolved.minecraftArguments = version.minecraftArguments;
            }
            if (version.libraries != null) {
                for (VersionJson.Library library : version.libraries) {
                    libraries.put(artifactKey(library.name), library); // дочерний перекрывает родительский
                }
            }
            if (version.arguments != null) {
                if (version.arguments.jvm != null) {
                    jvm.addAll(version.arguments.jvm);
                }
                if (version.arguments.game != null) {
                    game.addAll(version.arguments.game);
                }
            }
        }

        resolved.libraries = new ArrayList<>(libraries.values());
        resolved.jvmArgs = jvm;
        resolved.gameArgs = game;
        if (resolved.mainClass == null) {
            throw new LauncherException("Не удалось определить главный класс для версии " + versionId);
        }
        return resolved;
    }

    /**
     * Ключ дедупликации библиотек: {@code group:artifact[:classifier]} без версии, чтобы загрузчик
     * мог переопределить версию библиотеки ванильного манифеста.
     */
    private static String artifactKey(String name) {
        if (name == null) {
            return "";
        }
        String[] parts = name.split(":");
        if (parts.length < 2) {
            return name;
        }
        String classifier = parts.length > 3 ? ":" + parts[3] : "";
        return parts[0] + ":" + parts[1] + classifier;
    }

    private VersionJson load(String id) throws IOException {
        Path file = versionsDir.resolve(id + ".json");
        if (!Files.exists(file)) {
            throw new LauncherException("Не найден файл версии: " + file);
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            VersionJson version = gson.fromJson(reader, VersionJson.class);
            if (version == null) {
                throw new LauncherException("Пустой файл версии: " + file);
            }
            return version;
        }
    }
}

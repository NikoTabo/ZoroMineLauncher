package zoro.minerun;

import com.google.gson.Gson;
import zoro.config.Settings;

import java.io.FileReader;
import java.io.FileWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

public class ArgsGenerator {
    private final String gameDir; // C:/Users/Niko/Desktop/up/modpack
    private final Gson gson = new Gson();
    private final String osName = getOS();

    public ArgsGenerator(String gameDir) {
        this.gameDir = gameDir.replace("\\", "/");
    }

    public void generateArgsFile(String forgeId, String vanillaId, String username, String ram) throws Exception {
        Path root = Paths.get(gameDir);
        Path versionsDir = root.resolve("versions");
        Path librariesDir = root.resolve("libraries");
        Path assetsDir = root.resolve("assets");
        // Папка natives (если ты все же решишь распаковать туда DLL)
        Path nativesDir = versionsDir.resolve("natives");

        // Пути к твоим файлам
        Path forgeJsonPath = versionsDir.resolve(forgeId + ".json");
        Path vanillaJsonPath = versionsDir.resolve(vanillaId + ".json");
        Path forgeJarPath = versionsDir.resolve(forgeId + ".jar");

        ManifestPOJO forgeManifest = gson.fromJson(new FileReader(forgeJsonPath.toFile()), ManifestPOJO.class);
        ManifestPOJO vanillaManifest = gson.fromJson(new FileReader(vanillaJsonPath.toFile()), ManifestPOJO.class);

        // 1. Сборка Classpath
        Set<String> cpSet = new LinkedHashSet<>();
        processLibraries(vanillaManifest.libraries, librariesDir, cpSet);
        processLibraries(forgeManifest.libraries, librariesDir, cpSet);

        // Добавляем сам JAR NeoForge (neoforge-21.1.227.jar)
        if (Files.exists(forgeJarPath)) {
            cpSet.add(forgeJarPath.toAbsolutePath().toString().replace("\\", "/"));
        }

        String classpathString = String.join(";", cpSet);

        // 2. Переменные
        Map<String, String> vars = new HashMap<>();
        vars.put("${auth_player_name}", username);
        vars.put("${auth_uuid}", UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes()).toString());
        vars.put("${auth_access_token}", "0");
        vars.put("${user_type}", "legacy");
        vars.put("${version_type}", "release");
        vars.put("${natives_directory}", nativesDir.toAbsolutePath().toString().replace("\\", "/"));
        vars.put("${launcher_name}", "MineRun");
        vars.put("${launcher_version}", "1.0");
        vars.put("${classpath}", classpathString);
        vars.put("${library_directory}", librariesDir.toAbsolutePath().toString().replace("\\", "/"));
        vars.put("${classpath_separator}", ";");
        vars.put("${version_name}", forgeId);
        vars.put("${game_directory}", gameDir);
        vars.put("${assets_root}", assetsDir.toAbsolutePath().toString().replace("\\", "/"));
        vars.put("${assets_index_name}", vanillaManifest.assets != null ? vanillaManifest.assets : "17");
        vars.put("${library_context}", "fml");
        vars.put("${clientid}", "0");
        vars.put("${auth_xuid}", "0");
        vars.put("${resolution_width}", "854");
        vars.put("${resolution_height}", "480");
        vars.put("${quickPlayPath}", "");
        vars.put("${quickPlaySingleplayer}", "");
        vars.put("${quickPlayMultiplayer}", "");
        vars.put("${quickPlayRealms}", "");


        // 3. Формирование списка аргументов
        List<String> finalArgs = new ArrayList<>();
        finalArgs.add("-Xmx" + ram + "M");
        finalArgs.add("-Xms512M");

        // Добавляем JVM аргументы (сначала Ванила для нативов, потом Фордж для модулей)
        if (vanillaManifest.arguments != null && vanillaManifest.arguments.jvm != null) {
            finalArgs.addAll(parseArgs(vanillaManifest.arguments.jvm, vars));
        }
        if (forgeManifest.arguments != null && forgeManifest.arguments.jvm != null) {
            finalArgs.addAll(parseArgs(forgeManifest.arguments.jvm, vars));
        }

        String serverIp = Settings.getServerIP();
        finalArgs.add("--server");
        finalArgs.add(serverIp);
        finalArgs.add("--port");
        finalArgs.add("25565");

        // Главный класс
        finalArgs.add(forgeManifest.mainClass);

        // Game аргументы
        if (vanillaManifest.arguments != null && vanillaManifest.arguments.game != null) {
            finalArgs.addAll(parseArgs(vanillaManifest.arguments.game, vars));
        }
        if (forgeManifest.arguments != null && forgeManifest.arguments.game != null) {
            finalArgs.addAll(parseArgs(forgeManifest.arguments.game, vars));
        }

        // 4. Сохранение
        Path outFile = versionsDir.resolve("args.txt");
        try (FileWriter fw = new FileWriter(outFile.toFile())) {
            for (String arg : finalArgs) {
                fw.write(arg + System.lineSeparator());
            }
        }
        System.out.println("Готово! Файл создан: " + outFile);
    }

    private List<String> parseArgs(List<Object> source, Map<String, String> vars) {
        List<String> res = new ArrayList<>();
        for (Object e : source) {
            if (e instanceof String) {
                res.add(replace((String) e, vars));
            } else if (e instanceof Map) {
                Map<String, Object> obj = (Map<String, Object>) e;
                if (obj.containsKey("rules")) {
                    if (!isAllowed((List<Map<String, Object>>) obj.get("rules"))) continue;
                }
                Object value = obj.get("value");
                if (value instanceof String) res.add(replace((String) value, vars));
                else if (value instanceof List) {
                    for (String s : (List<String>) value) res.add(replace(s, vars));
                }
            }
        }
        return res;
    }

    private void processLibraries(List<ManifestPOJO.Library> libs, Path libDir, Set<String> cp) {
        if (libs == null) return;
        for (ManifestPOJO.Library lib : libs) {
            Path path = null;
            if (lib.downloads != null && lib.downloads.artifact != null && lib.downloads.artifact.path != null) {
                path = libDir.resolve(lib.downloads.artifact.path);
            } else if (lib.name != null) {
                path = libDir.resolve(mavenToPath(lib.name));
            }
            if (path != null && Files.exists(path)) {
                cp.add(path.toAbsolutePath().toString().replace("\\", "/"));
            }
        }
    }

    private String mavenToPath(String name) {
        String[] p = name.split(":");
        String g = p[0].replace(".", "/");
        return String.format("%s/%s/%s/%s-%s%s.jar", g, p[1], p[2], p[1], p[2], (p.length > 3 ? "-" + p[3] : ""));
    }

    private boolean isAllowed(List<Map<String, Object>> rules) {
        if (rules == null || rules.isEmpty()) return true;

        boolean allow = false;
        for (Map<String, Object> rule : rules) {
            if (rule.containsKey("features")) {
                continue;
            }

            String action = (String) rule.get("action");
            Map<String, String> os = (Map<String, String>) rule.get("os");

            if (action.equals("allow")) {
                if (os == null || osName.equals(os.get("name"))) {
                    allow = true;
                }
            } else if (action.equals("disallow")) {
                if (os == null || osName.equals(os.get("name"))) {
                    allow = false;
                }
            }
        }
        return allow;
    }

    private String replace(String s, Map<String, String> vars) {
        for (Map.Entry<String, String> entry : vars.entrySet()) {
            s = s.replace(entry.getKey(), entry.getValue());
        }
        return s;
    }

    private String getOS() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) return "windows";
        if (os.contains("mac")) return "osx";
        return "linux";
    }

    // ТЕСТОВЫЙ ЗАПУСК
    public static void main(String[] args) throws Exception {
        ArgsGenerator gen = new ArgsGenerator("C:/Users/Niko/Desktop/up/modpack");
        gen.generateArgsFile("neoforge-21.1.227", "1.21.1", "NikoPlayer", "4096");
    }
}
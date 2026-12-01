package zoro.infrastructure.launch;

import zoro.config.AppSettings;
import zoro.util.Log;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Собирает список аргументов командной строки для запуска Minecraft: classpath, JVM/game аргументы,
 * подстановка плейсхолдеров, учёт правил ОС. Не зависит от конкретного загрузчика (Forge/NeoForge).
 */
public class ArgsBuilder {
    private final Path gameDir;
    private final Path versionsDir;
    private final Path librariesDir;
    private final Path assetsDir;
    private final Path nativesDir;
    private final String osName = detectOs();

    public ArgsBuilder(Path gameDir) {
        this.gameDir = gameDir;
        this.versionsDir = gameDir.resolve("versions");
        this.librariesDir = gameDir.resolve("libraries");
        this.assetsDir = gameDir.resolve("assets");
        this.nativesDir = versionsDir.resolve("natives");
    }

    public List<String> build(ResolvedVersion version,
                              String loaderId,
                              String vanillaId,
                              Map<String, String> baseVars,
                              int ramMb,
                              String serverHost) {
        Set<String> classpath = new LinkedHashSet<>();
        for (VersionJson.Library library : version.libraries) {
            if (!isAllowed(library.rules)) {
                continue;
            }
            Path path = resolveLibrary(library);
            if (path != null && Files.exists(path)) {
                classpath.add(argPath(path));
            }
        }
        // На classpath идёт только собственный jar версии: у загрузчика это он же и перечислен
        // в его -DignoreList (${version_name}.jar), у ванильного запуска — ванильный. Jar
        // родительской версии добавлять нельзя: modlauncher увидит его как автоматический модуль
        // (например _1._21._1) и тот столкнётся с модулем minecraft из-за общих пакетов com.mojang.*.
        Path versionJar = versionsDir.resolve(loaderId + ".jar");
        if (!Files.exists(versionJar) && !loaderId.equals(vanillaId)) {
            versionJar = versionsDir.resolve(vanillaId + ".jar");
        }
        if (Files.exists(versionJar)) {
            classpath.add(argPath(versionJar));
        }

        String classpathString = String.join(File.pathSeparator, classpath);

        Map<String, String> vars = new HashMap<>(baseVars);
        vars.put("${classpath}", classpathString);
        vars.put("${classpath_separator}", File.pathSeparator);
        vars.put("${natives_directory}", argPath(nativesDir));
        vars.put("${library_directory}", argPath(librariesDir));
        vars.put("${launcher_name}", "ZoroModDownloader");
        vars.put("${launcher_version}", AppSettings.LAUNCHER_VERSION);
        vars.put("${version_name}", loaderId);
        vars.put("${game_directory}", argPath(gameDir));
        vars.put("${assets_root}", argPath(assetsDir));
        vars.put("${assets_index_name}", version.assetIndex != null ? version.assetIndex : "legacy");
        // Переходим на игровой сервер по имени хоста, без порта: порт из настроек относится к
        // серверу раздачи файлов, а не к игровому (у последнего свой, стандартный).
        String quickPlay = serverHost == null || serverHost.isBlank() ? "" : serverHost.trim();
        vars.put("${quickPlayMultiplayer}", quickPlay);

        List<String> args = new ArrayList<>();
        args.add("-Xmx" + ramMb + "M");
        args.add("-Xms512M");

        List<String> jvmArgs = parseArgs(version.jvmArgs, vars);
        args.addAll(jvmArgs);

        // Гарантируем classpath, если версия его не задаёт.
        if (!containsClasspath(args)) {
            args.add("-cp");
            args.add(classpathString);
        }

        args.add(version.mainClass);

        if (version.gameArgs != null && !version.gameArgs.isEmpty()) {
            args.addAll(parseArgs(version.gameArgs, vars));
        } else if (version.minecraftArguments != null) {
            args.addAll(splitLegacy(replace(version.minecraftArguments, vars)));
        }

        // Автопереход на сервер: version-JSON задаёт его через ${quickPlayMultiplayer},
        // а legacy-версии и версии без этого плейсхолдера получают флаг отсюда.
        if (!quickPlay.isEmpty() && !args.contains("--quickPlayMultiplayer")) {
            args.add("--quickPlayMultiplayer");
            args.add(quickPlay);
        }

        warnAboutUnknownPlaceholders(args);
        return args;
    }

    /** Незаполненный плейсхолдер означает, что новая версия JSON использует неизвестную переменную. */
    private static void warnAboutUnknownPlaceholders(List<String> args) {
        for (String arg : args) {
            int start = arg.indexOf("${");
            int end = arg.indexOf('}', start + 2);
            if (start >= 0 && end > start) {
                Log.warn("Не подставлен плейсхолдер " + arg.substring(start, end + 1)
                        + " — проверьте версию и загрузчик");
            }
        }
    }

    private Path resolveLibrary(VersionJson.Library library) {
        if (library.downloads != null && library.downloads.artifact != null
                && library.downloads.artifact.path != null) {
            return librariesDir.resolve(library.downloads.artifact.path);
        }
        if (library.name != null) {
            return librariesDir.resolve(mavenToPath(library.name));
        }
        return null;
    }

    private static String mavenToPath(String name) {
        String[] parts = name.split(":");
        String group = parts[0].replace('.', '/');
        String classifier = parts.length > 3 ? "-" + parts[3] : "";
        return String.format("%s/%s/%s/%s-%s%s.jar", group, parts[1], parts[2], parts[1], parts[2], classifier);
    }

    @SuppressWarnings("unchecked")
    private List<String> parseArgs(List<Object> source, Map<String, String> vars) {
        List<String> result = new ArrayList<>();
        if (source == null) {
            return result;
        }
        for (Object element : source) {
            if (element instanceof String string) {
                result.add(replace(string, vars));
            } else if (element instanceof Map<?, ?> map) {
                Map<String, Object> obj = (Map<String, Object>) map;
                if (obj.get("rules") instanceof List<?> rules && !isAllowedRules((List<Map<String, Object>>) rules)) {
                    continue;
                }
                Object value = obj.get("value");
                if (value instanceof String string) {
                    result.add(replace(string, vars));
                } else if (value instanceof List<?> list) {
                    for (Object item : list) {
                        result.add(replace(String.valueOf(item), vars));
                    }
                }
            }
        }
        return result;
    }

    private boolean isAllowed(List<VersionJson.Rule> rules) {
        if (rules == null || rules.isEmpty()) {
            return true;
        }
        boolean allow = false;
        for (VersionJson.Rule rule : rules) {
            if (rule.features != null) {
                continue;
            }
            boolean osMatches = rule.os == null || rule.os.name == null || osName.equals(rule.os.name);
            if ("allow".equals(rule.action) && osMatches) {
                allow = true;
            } else if ("disallow".equals(rule.action) && osMatches) {
                allow = false;
            }
        }
        return allow;
    }

    private boolean isAllowedRules(List<Map<String, Object>> rules) {
        if (rules == null || rules.isEmpty()) {
            return true;
        }
        boolean allow = false;
        for (Map<String, Object> rule : rules) {
            if (rule.containsKey("features")) {
                continue;
            }
            String action = (String) rule.get("action");
            Map<String, Object> os = (Map<String, Object>) rule.get("os");
            boolean osMatches = os == null || os.get("name") == null || osName.equals(os.get("name"));
            if ("allow".equals(action) && osMatches) {
                allow = true;
            } else if ("disallow".equals(action) && osMatches) {
                allow = false;
            }
        }
        return allow;
    }

    private static boolean containsClasspath(List<String> args) {
        for (String arg : args) {
            if (arg.equals("-cp") || arg.equals("--class-path") || arg.startsWith("--class-path=")) {
                return true;
            }
        }
        return false;
    }

    private static List<String> splitLegacy(String arguments) {
        List<String> result = new ArrayList<>();
        for (String token : arguments.trim().split("\\s+")) {
            if (!token.isEmpty()) {
                result.add(token);
            }
        }
        return result;
    }

    private static String replace(String value, Map<String, String> vars) {
        String result = value;
        for (Map.Entry<String, String> entry : vars.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private static String argPath(Path path) {
        return path.toAbsolutePath().normalize().toString().replace('\\', '/');
    }

    private static String detectOs() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) {
            return "windows";
        }
        if (os.contains("mac")) {
            return "osx";
        }
        return "linux";
    }

    /** Базовые переменные, зависящие только от пользователя. */
    public static Map<String, String> baseVars(String username) {
        Map<String, String> vars = new HashMap<>();
        vars.put("${auth_player_name}", username);
        vars.put("${auth_uuid}", UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes()).toString());
        vars.put("${auth_access_token}", "0");
        vars.put("${auth_session}", "0");
        vars.put("${user_type}", "legacy");
        vars.put("${version_type}", "release");
        vars.put("${clientid}", "0");
        vars.put("${auth_xuid}", "0");
        vars.put("${resolution_width}", "854");
        vars.put("${resolution_height}", "480");
        vars.put("${quickPlayPath}", "");
        vars.put("${quickPlaySingleplayer}", "");
        vars.put("${quickPlayMultiplayer}", "");
        vars.put("${quickPlayRealms}", "");
        return vars;
    }
}

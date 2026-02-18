package zoro.minerun;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

public class ArgsGenerator {
    private final String gameDir;
    private final Gson gson = new Gson();
    private final String osName = getOS();

    public ArgsGenerator(String gameDir) {
        this.gameDir = gameDir;
    }

    public void generateArgsFile(String forgeVersionId, String vanillaVersionId, String username, String ram) throws Exception {
        Path versionsDir = Paths.get(gameDir, "versions");
        Path librariesDir = Paths.get(gameDir, "libraries");
        Path nativesDir = versionsDir.resolve("natives");

        Path forgeJsonPath = versionsDir.resolve(forgeVersionId + ".json");
        Path vanillaJsonPath = versionsDir.resolve(vanillaVersionId + ".json");
        Path forgeJarPath = versionsDir.resolve(forgeVersionId + ".jar");

        if (!Files.exists(forgeJsonPath) || !Files.exists(vanillaJsonPath))
            throw new IOException("Один из JSON файлов версии не найден в " + versionsDir);

        ManifestPOJO forgeManifest = gson.fromJson(new FileReader(forgeJsonPath.toFile()), ManifestPOJO.class);
        ManifestPOJO vanillaManifest = gson.fromJson(new FileReader(vanillaJsonPath.toFile()), ManifestPOJO.class);

        // 1. Сборка Classpath
        List<String> cpList = new ArrayList<>();
        processLibraries(vanillaManifest.libraries, librariesDir, cpList);
        processLibraries(forgeManifest.libraries, librariesDir, cpList);
        cpList.add(forgeJarPath.toAbsolutePath().toString().replace("\\", "/"));
        String classpathString = String.join(";", cpList);
        String offlineUuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes()).toString();

        // 2. Переменные
        Map<String, String> vars = new HashMap<>();
        vars.put("${auth_player_name}", username);
        vars.put("${auth_uuid}", offlineUuid);
        vars.put("${auth_access_token}", "dummy_token");
        vars.put("${user_type}", "legacy");
        vars.put("${version_type}", "release");
        vars.put("${natives_directory}", nativesDir.toAbsolutePath().toString().replace("\\", "/"));
        vars.put("${launcher_name}", "ZoroLauncher");
        vars.put("${launcher_version}", "1.0");
        vars.put("${classpath}", classpathString); // ЭТО ВАЖНО
        vars.put("${library_directory}", librariesDir.toAbsolutePath().toString().replace("\\", "/"));
        vars.put("${classpath_separator}", ";");
        vars.put("${version_name}", forgeVersionId);
        vars.put("${game_directory}", gameDir.replace("\\", "/"));
        vars.put("${assets_root}", Paths.get(gameDir, "assets").toAbsolutePath().toString().replace("\\", "/"));
        vars.put("${assets_index_name}", vanillaManifest.assets != null ? vanillaManifest.assets : "5");
        vars.put("${library_context}", "fml");
        vars.put("${resolution_width}", "854");
        vars.put("${resolution_height}", "480");
        vars.put("${clientid}", "0");
        vars.put("${auth_xuid}", "0");
        vars.put("${quickPlayPath}", "");
        vars.put("${quickPlaySingleplayer}", "");
        vars.put("${quickPlayMultiplayer}", "");
        vars.put("${quickPlayRealms}", "");

        // 3. ФОРМИРОВАНИЕ АРГУМЕНТОВ (ОБЪЕДИНЕНИЕ)
        List<String> finalArgs = new ArrayList<>();
        finalArgs.add("-Xmx" + ram + "M");
        finalArgs.add("-Xms512M");

        // JVM аргументы: берем и из Ванилы (там нативы), и из Форджа (там модули)
        if (vanillaManifest.arguments != null && vanillaManifest.arguments.jvm != null) {
            finalArgs.addAll(parseArgs(vanillaManifest.arguments.jvm, vars));
        }
        if (forgeManifest.arguments != null && forgeManifest.arguments.jvm != null) {
            finalArgs.addAll(parseArgs(forgeManifest.arguments.jvm, vars));
        }

        // Если в JSON-ах почему-то не оказалось параметра -cp, добавляем его вручную
        if (!finalArgs.contains("-cp")) {
            finalArgs.add("-cp");
            finalArgs.add(classpathString);
        }

        // Главный класс
        finalArgs.add(forgeManifest.mainClass);

        // Game аргументы: ОБЯЗАТЕЛЬНО объединяем (Ванила дает ник, Фордж дает мишень запуска)
        if (vanillaManifest.arguments != null && vanillaManifest.arguments.game != null) {
            finalArgs.addAll(parseArgs(vanillaManifest.arguments.game, vars));
        }
        if (forgeManifest.arguments != null && forgeManifest.arguments.game != null) {
            finalArgs.addAll(parseArgs(forgeManifest.arguments.game, vars));
        }

        // 4. Сохранение в versions/args.txt
        Path outFile = versionsDir.resolve("args.txt");
        Files.createDirectories(outFile.getParent()); // Создаем папку если нет
        try (FileWriter fw = new FileWriter(outFile.toFile())) {
            for (String arg : finalArgs) {
                fw.write(arg + System.lineSeparator());
            }
        }
    }

    // Вспомогательные методы (processLibraries, isAllowed, parseArgs, replace, getOS)
    // оставляем такими же, как в прошлом моем сообщении.
    // Обязательно проверь parseArgs, чтобы он корректно обрабатывал JsonObject (value).
    private List<String> parseArgs(List<JsonElement> source, Map<String, String> vars) {
        List<String> res = new ArrayList<>();
        for (JsonElement e : source) {
            if (e.isJsonPrimitive()) {
                // Обычная строка - добавляем всегда
                res.add(replace(e.getAsString(), vars));
            } else if (e.isJsonObject()) {
                JsonObject obj = e.getAsJsonObject();

                // --- ПРОВЕРКА ПРАВИЛ (RULES) ---
                if (obj.has("rules")) {
                    // Превращаем JsonArray правил в список объектов Rule
                    ManifestPOJO.Rule[] rulesArray = gson.fromJson(obj.get("rules"), ManifestPOJO.Rule[].class);
                    // Если правила не разрешают эту ОС, пропускаем весь этот объект
                    if (!isAllowed(Arrays.asList(rulesArray))) {
                        continue;
                    }
                }
                // -------------------------------

                if (obj.has("value")) {
                    JsonElement val = obj.get("value");
                    if (val.isJsonPrimitive()) {
                        res.add(replace(val.getAsString(), vars));
                    } else if (val.isJsonArray()) {
                        for (JsonElement sub : val.getAsJsonArray()) {
                            res.add(replace(sub.getAsString(), vars));
                        }
                    }
                }
            }
        }
        return res;
    }

    private void processLibraries(List<ManifestPOJO.Library> libs, Path libDir, List<String> cp) {
        if (libs == null) return;
        for (ManifestPOJO.Library lib : libs) {
            if (!isAllowed(lib.rules)) continue;
            if (lib.downloads != null && lib.downloads.artifact != null) {
                String path = lib.downloads.artifact.path;
                if (path != null && !path.trim().isEmpty()) {
                    Path full = libDir.resolve(path);
                    if (Files.exists(full)) {
                        cp.add(full.toAbsolutePath().toString().replace("\\", "/"));
                    }
                }
            }
        }
    }

    private boolean isAllowed(List<ManifestPOJO.Rule> rules) {
        if (rules == null || rules.isEmpty()) return true;

        boolean allow = false;
        for (ManifestPOJO.Rule r : rules) {
            // Если в правиле есть блок features (например, is_demo_user),
            // мы его игнорируем (не разрешаем), чтобы не включился демо-режим.
            if (r.features != null) {
                continue;
            }

            if ("allow".equals(r.action)) {
                // Если условия по ОС нет или оно совпадает с нашей ОС
                if (r.os == null || osName.equals(r.os.name)) {
                    allow = true;
                }
            } else if ("disallow".equals(r.action)) {
                // Если ОС совпадает и действие disallow — запрещаем
                if (r.os == null || osName.equals(r.os.name)) {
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

        if (s.contains("${")) {
            System.out.println("ПРЕДУПРЕЖДЕНИЕ: Нераспознанная переменная в JSON: " + s);
            // Можно либо оставить как есть, либо принудительно очистить:
            // s = s.replaceAll("\\$\\{.*?\\}", "0");
        }

        return s;
    }

    private String getOS() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) return "windows";
        if (os.contains("mac")) return "osx";
        return "linux";
    }
}
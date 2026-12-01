package zoro.infrastructure.launch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Проверяет, что один и тот же код собирает аргументы и для Forge 1.20.1, и для NeoForge 1.21.1.
 * Фикстуры повторяют структуру реальных version-JSON (modern {@code arguments}, {@code inheritsFrom},
 * плейсхолдеры в module path и правила ОС).
 */
class LoaderLaunchArgsTest {

    @Test
    void buildsForge_1_20_1Arguments(@TempDir Path gameDir) throws IOException {
        writeForgeFixtures(gameDir);

        ResolvedVersion version = new VersionResolver(gameDir.resolve("versions"))
                .resolve("1.20.1-forge-47.2.0");
        assertEquals("cpw.mods.bootstraplauncher.BootstrapLauncher", version.mainClass,
                "главный класс берётся из Forge, а не из vanilla");

        List<String> args = new ArgsBuilder(gameDir).build(version, "1.20.1-forge-47.2.0", "1.20.1",
                ArgsBuilder.baseVars("Steve"), 4096, "mc.example.com");

        assertTrue(containsSequence(args, "--launchTarget", "forgeclient"), "цель запуска Forge");
        assertTrue(containsSequence(args, "--fml.mcVersion", "1.20.1"));
        assertTrue(containsSequence(args, "--fml.forgeVersion", "47.2.0"));

        // Module path: ${library_directory}/${classpath_separator} должны быть подставлены.
        int modulePath = args.indexOf("-p");
        assertTrue(modulePath > 0, "Forge требует module path");
        String path = args.get(modulePath + 1);
        assertTrue(path.contains("bootstraplauncher"), path);
        assertTrue(path.contains(File.pathSeparator), "разделитель берётся из файловой системы");

        // ${version_name} в -DignoreList указывает на версию загрузчика.
        assertTrue(args.stream().anyMatch(arg -> arg.startsWith("-DignoreList=")
                && arg.contains("1.20.1-forge-47.2.0.jar")), "версия загрузчика подставлена");

        assertTrue(args.contains("-Dminecraft.launcher.version=" + zoro.config.AppSettings.LAUNCHER_VERSION),
                "версия лаунчера подставлена");
        assertTrue(args.contains("--assetsDir") && args.contains("--assetIndex"), "аргументы vanilla");
        assertTrue(args.contains("5"), "asset index из vanilla-манифеста");

        String classpath = args.get(args.indexOf("-cp") + 1);
        assertTrue(classpath.endsWith("1.20.1-forge-47.2.0.jar"), classpath);
        assertEquals(1, count(args, "--quickPlayMultiplayer"), "автопереход на сервер ровно один раз");
        // Порт из настроек относится к серверу раздачи файлов, игровому он не передаётся.
        assertTrue(containsSequence(args, "--quickPlayMultiplayer", "mc.example.com"));

        assertNoPlaceholders(args);
    }

    @Test
    void buildsNeoForge_1_21_1Arguments(@TempDir Path gameDir) throws IOException {
        writeNeoForgeFixtures(gameDir);

        ResolvedVersion version = new VersionResolver(gameDir.resolve("versions"))
                .resolve("neoforge-21.1.265");
        List<String> args = new ArgsBuilder(gameDir).build(version, "neoforge-21.1.265", "1.21.1",
                ArgsBuilder.baseVars("Steve"), 4096, "mc.example.com");

        assertTrue(containsSequence(args, "--fml.forgeVersion", "21.1.265"));
        assertTrue(args.stream().anyMatch(arg -> arg.startsWith("-DignoreList=")
                && arg.contains("client-extra,neoforge-21.1.265.jar")), "плейсхолдер версии в ignoreList");
        assertTrue(containsSequence(args, "--launchTarget", "forgeclient"));
        assertEquals(1, count(args, "--quickPlayMultiplayer"));
        assertNoPlaceholders(args);
    }

    /** Нет подстановки плейсхолдера в module path — не должно остаться ``${...}`` ни в одном аргументе. */
    private static void assertNoPlaceholders(List<String> args) {
        for (String arg : args) {
            assertFalse(arg.contains("${"), "не подставлен плейсхолдер: " + arg);
        }
    }

    private static boolean containsSequence(List<String> args, String... sequence) {
        outer:
        for (int i = 0; i + sequence.length <= args.size(); i++) {
            for (int j = 0; j < sequence.length; j++) {
                if (!args.get(i + j).equals(sequence[j])) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    private static int count(List<String> args, String value) {
        return (int) args.stream().filter(value::equals).count();
    }

    private static void writeForgeFixtures(Path gameDir) throws IOException {
        writeVanilla(gameDir, "1.20.1", "5");
        for (String library : List.of(
                "cpw/mods/bootstraplauncher/1.1.2/bootstraplauncher-1.1.2.jar",
                "cpw/mods/securejarhandler/2.1.10/securejarhandler-2.1.10.jar",
                "net/minecraftforge/forge/1.20.1-47.2.0/forge-1.20.1-47.2.0-universal.jar",
                "org/ow2/asm/asm/9.5/asm-9.5.jar",
                "com/mojang/netty/4.1.97/netty-4.1.97.jar")) {
            touch(gameDir.resolve("libraries").resolve(library));
        }
        touch(gameDir.resolve("versions").resolve("1.20.1-forge-47.2.0.jar"));
        write(gameDir, "1.20.1-forge-47.2.0", """
                {
                  "id": "1.20.1-forge-47.2.0",
                  "inheritsFrom": "1.20.1",
                  "mainClass": "cpw.mods.bootstraplauncher.BootstrapLauncher",
                  "libraries": [
                    { "name": "net.minecraftforge:forge:1.20.1-47.2.0",
                      "downloads": { "artifact": { "path": "net/minecraftforge/forge/1.20.1-47.2.0/forge-1.20.1-47.2.0-universal.jar" } } },
                    { "name": "cpw.mods:bootstraplauncher:1.1.2" },
                    { "name": "cpw.mods:securejarhandler:2.1.10" },
                    { "name": "org.ow2.asm:asm:9.5" }
                  ],
                  "arguments": {
                    "jvm": [
                      "-Djava.net.preferIPv6Addresses=system",
                      "-DignoreList=bootstraplauncher,securejarhandler,asm,client-extra,${version_name}.jar",
                      "-DlibraryDirectory=${library_directory}",
                      "-p", "${library_directory}/cpw/mods/bootstraplauncher/1.1.2/bootstraplauncher-1.1.2.jar${classpath_separator}${library_directory}/cpw/mods/securejarhandler/2.1.10/securejarhandler-2.1.10.jar",
                      "--add-modules", "ALL-MODULE-PATH",
                      "--add-opens", "java.base/java.util.jar=cpw.mods.securejarhandler",
                      { "rules": [ { "action": "allow", "os": { "name": "windows" } } ],
                        "value": [ "-Dos.name=Windows", "-Dos.version=10.0" ] }
                    ],
                    "game": [
                      "--launchTarget", "forgeclient",
                      "--fml.forgeVersion", "47.2.0",
                      "--fml.mcVersion", "1.20.1",
                      "--fml.forgeGroup", "net.minecraftforge",
                      "--fml.mcpVersion", "20230612.114412"
                    ]
                  }
                }
                """);
    }

    private static void writeNeoForgeFixtures(Path gameDir) throws IOException {
        writeVanilla(gameDir, "1.21.1", "17");
        touch(gameDir.resolve("libraries/cpw/mods/bootstraplauncher/2.0.2/bootstraplauncher-2.0.2.jar"));
        touch(gameDir.resolve("libraries/com/mojang/netty/4.1.97/netty-4.1.97.jar"));
        touch(gameDir.resolve("versions/neoforge-21.1.265.jar"));
        write(gameDir, "neoforge-21.1.265", """
                {
                  "id": "neoforge-21.1.265",
                  "inheritsFrom": "1.21.1",
                  "mainClass": "cpw.mods.bootstraplauncher.BootstrapLauncher",
                  "libraries": [
                    { "name": "net.neoforged:neoforge:21.1.265" },
                    { "name": "cpw.mods:bootstraplauncher:2.0.2" }
                  ],
                  "arguments": {
                    "jvm": [
                      "-Djava.net.preferIPv6Addresses=system",
                      "-DignoreList=client-extra,${version_name}.jar",
                      "-DlibraryDirectory=${library_directory}",
                      "-p", "${library_directory}/cpw/mods/bootstraplauncher/2.0.2/bootstraplauncher-2.0.2.jar",
                      "--add-modules", "ALL-MODULE-PATH"
                    ],
                    "game": [ "--launchTarget", "forgeclient", "--fml.forgeVersion", "21.1.265" ]
                  }
                }
                """);
    }

    /** Ванильный манифест: modern arguments, включая rule-объекты с features (их нужно пропускать). */
    private static void writeVanilla(Path gameDir, String vanillaId, String assetIndex) throws IOException {
        write(gameDir, vanillaId, """
                {
                  "id": "%s",
                  "mainClass": "net.minecraft.client.main.Main",
                  "assets": "%s",
                  "assetIndex": { "id": "%s" },
                  "libraries": [ { "name": "com.mojang:netty:4.1.97" } ],
                  "arguments": {
                    "jvm": [
                      { "rules": [ { "action": "allow", "os": { "name": "windows" } } ],
                        "value": "-XX:HeapDumpPath=MojangTricksIntelDriversForPerformance_javaw.exe_minecraft.exe.heapdump" },
                      "-Djava.library.path=${natives_directory}",
                      "-Dminecraft.launcher.brand=${launcher_name}",
                      "-Dminecraft.launcher.version=${launcher_version}",
                      "-cp", "${classpath}"
                    ],
                    "game": [
                      "--username", "${auth_player_name}",
                      "--version", "${version_name}",
                      "--gameDir", "${game_directory}",
                      "--assetsDir", "${assets_root}",
                      "--assetIndex", "${assets_index_name}",
                      "--uuid", "${auth_uuid}",
                      "--accessToken", "${auth_access_token}",
                      "--userType", "${user_type}",
                      "--versionType", "${version_type}",
                      { "rules": [ { "action": "allow", "features": { "is_quick_play_multiplayer": true } } ],
                        "value": [ "--quickPlayMultiplayer", "${quickPlayMultiplayer}" ] }
                    ]
                  }
                }
                """.formatted(vanillaId, assetIndex, assetIndex));
    }

    private static void touch(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, "jar");
    }

    private static void write(Path gameDir, String id, String json) throws IOException {
        Path versions = gameDir.resolve("versions");
        Files.createDirectories(versions);
        Files.writeString(versions.resolve(id + ".json"), json);
    }
}

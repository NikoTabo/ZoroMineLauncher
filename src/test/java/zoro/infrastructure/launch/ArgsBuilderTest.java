package zoro.infrastructure.launch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArgsBuilderTest {

    @Test
    void buildsClasspathAndGameArguments(@TempDir Path gameDir) throws IOException {
        Path library = gameDir.resolve("libraries/com/mojang/netty/4.1.97/netty-4.1.97.jar");
        Files.createDirectories(library.getParent());
        Files.writeString(library, "jar");
        Files.createDirectories(gameDir.resolve("versions"));
        Files.writeString(gameDir.resolve("versions").resolve("loader.jar"), "jar");

        ResolvedVersion version = new ResolvedVersion();
        version.mainClass = "net.minecraft.client.main.Main";
        version.assetIndex = "5";
        version.libraries = List.of(library("com.mojang:netty:4.1.97"));
        version.jvmArgs = List.of("-Djava.library.path=${natives_directory}");
        version.gameArgs = List.of("--username", "${auth_player_name}", "--gameDir", "${game_directory}");

        List<String> args = new ArgsBuilder(gameDir).build(version, "loader", "vanilla",
                ArgsBuilder.baseVars("Steve"), 2048, "mc.example.com");

        String classpath = args.get(args.indexOf("-cp") + 1);
        assertTrue(classpath.contains("libraries/com/mojang/netty/4.1.97/netty-4.1.97.jar"));
        assertTrue(classpath.endsWith("versions/loader.jar"));
        assertFalse(classpath.contains("\\"), "в аргументах используются прямые слэши");
        assertTrue(args.contains("-Xmx2048M"));
        assertTrue(args.contains("net.minecraft.client.main.Main"));
        assertTrue(args.contains("Steve"));

        int index = args.indexOf("--quickPlayMultiplayer");
        assertTrue(index > 0, "должен быть автопереход на сервер");
        // Порт из настроек принадлежит серверу раздачи файлов, игровому он не передаётся.
        assertEquals("mc.example.com", args.get(index + 1));
    }

    @Test
    void doesNotPutParentVanillaJarOnClasspath(@TempDir Path gameDir) throws IOException {
        // Так выглядит настоящая установка NeoForge: в versions/ лежат и <загрузчик>.jar,
        // и <версия>.jar с тем же самым клиентом. Если положить в classpath оба, modlauncher
        // падает с ResolutionException: модуль _1._21._1 конфликтует с модулем minecraft
        // из-за общих пакетов com.mojang.*.
        Files.createDirectories(gameDir.resolve("versions"));
        Files.writeString(gameDir.resolve("versions").resolve("neoforge-21.1.268.jar"), "jar");
        Files.writeString(gameDir.resolve("versions").resolve("1.21.1.jar"), "jar");

        ResolvedVersion version = new ResolvedVersion();
        version.mainClass = "cpw.mods.bootstraplauncher.BootstrapLauncher";
        version.libraries = List.of();
        version.gameArgs = List.of();

        List<String> args = new ArgsBuilder(gameDir).build(version,
                "neoforge-21.1.268", "1.21.1", ArgsBuilder.baseVars("Steve"), 2048, null);

        String classpath = args.get(args.indexOf("-cp") + 1);
        assertTrue(classpath.endsWith("versions/neoforge-21.1.268.jar"));
        assertFalse(classpath.contains("1.21.1.jar"), "ванильный jar родителя не попадает в classpath");
    }

    @Test
    void skipsLibrariesWithRuleThatDisallowsCurrentOs(@TempDir Path gameDir) throws IOException {
        Path allowed = gameDir.resolve("libraries/libs/allowed/1/allowed-1.jar");
        Path denied = gameDir.resolve("libraries/libs/denied/1/denied-1.jar");
        Files.createDirectories(allowed.getParent());
        Files.createDirectories(denied.getParent());
        Files.writeString(allowed, "jar");
        Files.writeString(denied, "jar");

        Files.createDirectories(gameDir.resolve("versions"));
        Files.writeString(gameDir.resolve("versions").resolve("loader.jar"), "jar");

        String currentOs = System.getProperty("os.name").toLowerCase().contains("win") ? "windows" : "linux";

        ResolvedVersion version = new ResolvedVersion();
        version.mainClass = "Main";
        version.libraries = List.of(
                libraryWithRules("libs:allowed:1", "allow", currentOs),
                libraryWithRules("libs:denied:1", "disallow", currentOs));
        version.gameArgs = List.of();

        List<String> args = new ArgsBuilder(gameDir).build(version, "loader", "vanilla",
                ArgsBuilder.baseVars("Steve"), 1024, null);

        String classpath = args.get(args.indexOf("-cp") + 1);
        assertTrue(classpath.contains("allowed-1.jar"));
        assertFalse(classpath.contains("denied-1.jar"));
    }

    private static VersionJson.Library library(String name) {
        VersionJson.Library library = new VersionJson.Library();
        library.name = name;
        return library;
    }

    private static VersionJson.Library libraryWithRules(String name, String action, String os) {
        VersionJson.Library library = library(name);
        VersionJson.Rule rule = new VersionJson.Rule();
        rule.action = action;
        rule.os = new VersionJson.Rule.Os();
        rule.os.name = os;
        library.rules = List.of(rule);
        return library;
    }
}

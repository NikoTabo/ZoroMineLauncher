package zoro.infrastructure.launch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import zoro.domain.LauncherException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionResolverTest {

    @Test
    void mergesNeoForgeChainOverVanilla(@TempDir Path dir) throws IOException {
        writeVanilla(dir);
        write(dir, "neoforge-21.1.72", """
                {
                  "id": "neoforge-21.1.72",
                  "inheritsFrom": "1.21.1",
                  "mainClass": "cpw.mods.bootstraplauncher.BootstrapLauncher",
                  "libraries": [
                    { "name": "net.neoforged:neoforge:21.1.72" },
                    { "name": "org.ow2.asm:asm:9.7" }
                  ],
                  "arguments": {
                    "jvm": [ "-Djava.net.preferIPv6Addresses=system", "-p", "${library_directory}/cpw/mods/bootstraplauncher/2.0.2/bootstraplauncher.jar" ],
                    "game": [ "--fml.forgeVersion", "21.1.72" ]
                  }
                }
                """);

        ResolvedVersion resolved = new VersionResolver(dir.resolve("versions")).resolve("neoforge-21.1.72");

        assertEquals("cpw.mods.bootstraplauncher.BootstrapLauncher", resolved.mainClass);
        assertEquals("5", resolved.assetIndex, "asset index берётся из vanilla");
        List<String> names = resolved.libraries.stream().map(library -> library.name).toList();
        assertTrue(names.contains("com.mojang:netty:4.1.97"), "библиотеки родителя сохраняются");
        assertTrue(names.contains("net.neoforged:neoforge:21.1.72"));
        assertEquals(3, names.size());
        assertEquals("-Djava.library.path=${natives_directory}", resolved.jvmArgs.get(0),
                "jvm-аргументы наследуются от vanilla");
        assertEquals(4, resolved.jvmArgs.size());
        assertEquals("-Djava.net.preferIPv6Addresses=system", resolved.jvmArgs.get(1),
                "jvm-аргументы загрузчика идут после родительских");
        assertEquals(List.of("--username", "${auth_player_name}", "--fml.forgeVersion", "21.1.72"),
                List.of(resolved.gameArgs.get(0), resolved.gameArgs.get(1),
                        resolved.gameArgs.get(2), resolved.gameArgs.get(3)),
                "game-аргументы: сначала родительские, затем дочерние");
    }

    @Test
    void childLibraryOverridesParentLibraryWithSameCoordinates(@TempDir Path dir) throws IOException {
        writeVanilla(dir);
        write(dir, "forge-1.20.1", """
                {
                  "id": "forge-1.20.1",
                  "inheritsFrom": "1.21.1",
                  "mainClass": "cpw.mods.bootstraplauncher.BootstrapLauncher",
                  "libraries": [ { "name": "com.mojang:netty:4.1.99" } ]
                }
                """);

        ResolvedVersion resolved = new VersionResolver(dir.resolve("versions")).resolve("forge-1.20.1");

        List<String> names = resolved.libraries.stream().map(library -> library.name).toList();
        assertTrue(names.contains("com.mojang:netty:4.1.99"));
        assertEquals(1, names.size(), "дубликаты по group:artifact перекрываются дочерней версией");
    }

    @Test
    void failsWhenVersionFileMissing(@TempDir Path dir) {
        assertThrows(LauncherException.class,
                () -> new VersionResolver(dir.resolve("versions")).resolve("absent"));
    }

    private static void writeVanilla(Path dir) throws IOException {
        write(dir, "1.21.1", """
                {
                  "id": "1.21.1",
                  "mainClass": "net.minecraft.client.main.Main",
                  "assets": "5",
                  "assetIndex": { "id": "5" },
                  "libraries": [ { "name": "com.mojang:netty:4.1.97" } ],
                  "arguments": {
                    "jvm": [ "-Djava.library.path=${natives_directory}" ],
                    "game": [ "--username", "${auth_player_name}" ]
                  }
                }
                """);
    }

    private static void write(Path dir, String id, String json) throws IOException {
        Path versions = dir.resolve("versions");
        Files.createDirectories(versions);
        Files.writeString(versions.resolve(id + ".json"), json);
    }
}

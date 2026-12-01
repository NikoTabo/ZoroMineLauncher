package zoro.domain.policy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import zoro.domain.LauncherException;
import zoro.domain.model.Manifest;
import zoro.domain.model.ManifestFile;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PathGuardTest {
    private static final String HASH = "a".repeat(64);

    @Test
    void normalizesBackslashes() {
        assertEquals("mods/a.jar", PathGuard.normalize("mods\\a.jar"));
    }

    @Test
    void rejectsTraversal() {
        assertThrows(LauncherException.class, () -> PathGuard.normalize("../secret.txt"));
        assertThrows(LauncherException.class, () -> PathGuard.normalize("mods/../../secret.txt"));
    }

    @Test
    void rejectsAbsolutePaths() {
        assertThrows(LauncherException.class, () -> PathGuard.normalize("/etc/passwd"));
        assertThrows(LauncherException.class, () -> PathGuard.normalize("C:/Windows/system32"));
    }

    @Test
    void rejectsEmptyPath() {
        assertThrows(LauncherException.class, () -> PathGuard.normalize(""));
        assertThrows(LauncherException.class, () -> PathGuard.normalize("mods//a.jar"));
    }

    @Test
    void resolveInRootStaysInsideGameFolder(@TempDir Path root) {
        Path resolved = PathGuard.resolveInRoot(root, "mods/a.jar");
        assertTrue(resolved.startsWith(root.toAbsolutePath().normalize()));
        assertThrows(LauncherException.class, () -> PathGuard.resolveInRoot(root, "../escape.txt"));
    }

    @Test
    void rejectsDuplicatePathsInManifest() {
        Manifest manifest = manifest(file("mods/a.jar"), file("mods/a.jar"));

        LauncherException error = assertThrows(LauncherException.class,
                () -> PathGuard.validateManifest(manifest));
        assertTrue(error.getMessage().contains("Дубликат"));
    }

    @Test
    void rejectsInvalidHash() {
        Manifest manifest = manifest(new ManifestFile("mods/a.jar", 1, "not-a-hash"));

        assertThrows(LauncherException.class, () -> PathGuard.validateManifest(manifest));
    }

    @Test
    void rejectsNegativeAndHugeSizes() {
        assertThrows(LauncherException.class,
                () -> PathGuard.validateManifest(manifest(new ManifestFile("mods/a.jar", -1, HASH))));
        assertThrows(LauncherException.class,
                () -> PathGuard.validateManifest(manifest(new ManifestFile("mods/a.jar", Long.MAX_VALUE, HASH))));
    }

    @Test
    void acceptsValidManifest() {
        PathGuard.validateManifest(manifest(file("mods/a.jar"), file("config/b.toml")));
    }

    private static ManifestFile file(String path) {
        return new ManifestFile(path, 10, HASH);
    }

    private static Manifest manifest(ManifestFile... files) {
        Manifest manifest = new Manifest();
        manifest.managedPaths = List.of("mods", "config");
        manifest.files = new ArrayList<>(List.of(files));
        return manifest;
    }
}

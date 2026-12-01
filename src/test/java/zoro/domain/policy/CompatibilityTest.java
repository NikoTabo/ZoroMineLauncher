package zoro.domain.policy;

import org.junit.jupiter.api.Test;
import zoro.domain.LauncherException;
import zoro.domain.model.Manifest;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Один лаунчер обслуживает и Forge-, и NeoForge-серверы, поэтому проверка версии сравнивает
 * числовые сегменты: серверу {@code "2.2"} подходит лаунчер {@code "2.3"}.
 */
class CompatibilityTest {

    @Test
    void acceptsNewerLauncherForOlderRequirement() {
        assertDoesNotThrow(() -> Compatibility.requireCompatible(manifest("2.2"), "2.3"));
        assertDoesNotThrow(() -> Compatibility.requireCompatible(manifest("2.2(neo)"), "2.3"));
        assertDoesNotThrow(() -> Compatibility.requireCompatible(manifest("2.3"), "2.3(neo)"));
    }

    @Test
    void rejectsOlderLauncher() {
        LauncherException error = assertThrows(LauncherException.class,
                () -> Compatibility.requireCompatible(manifest("2.4"), "2.3"));
        assertTrue(error.getMessage().contains("2.4"), error.getMessage());
    }

    @Test
    void rejectsWhenMajorVersionTooLow() {
        assertThrows(LauncherException.class,
                () -> Compatibility.requireCompatible(manifest("3.0"), "2.9"));
    }

    @Test
    void ignoresMissingRequirement() {
        assertDoesNotThrow(() -> Compatibility.requireCompatible(manifest("   "), "2.3"));
        assertDoesNotThrow(() -> Compatibility.requireCompatible(new Manifest(), "2.3"));
    }

    @Test
    void rejectsNullManifest() {
        assertThrows(LauncherException.class, () -> Compatibility.requireCompatible(null, "2.3"));
    }

    private static Manifest manifest(String loaderVersion) {
        Manifest manifest = new Manifest();
        manifest.loaderVersion = loaderVersion;
        return manifest;
    }
}

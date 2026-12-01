package zoro.application.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import zoro.application.ports.StateStore;
import zoro.domain.model.Manifest;
import zoro.domain.model.ManifestFile;
import zoro.domain.model.ModEntry;
import zoro.domain.model.ModStatus;
import zoro.domain.model.PackState;
import zoro.domain.model.SyncPlan;
import zoro.domain.policy.SyncPlanner;
import zoro.util.HashUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Окно «Моды» должно показывать не только серверные файлы, но и моды самого пользователя —
 * с возможностью защитить их от удаления.
 */
class ModCatalogServiceTest {

    @Test
    void listsUserModsAlongsideServerFiles(@TempDir Path gameDir) throws IOException {
        String serverHash = write(gameDir, "mods/server-mod.jar", "с сервера");
        write(gameDir, "mods/user-mod.jar", "мой мод");
        Files.createDirectories(gameDir.resolve("mods/sub"));
        write(gameDir, "mods/sub/extra.jar", "в подпапке");

        InMemoryStateStore store = new InMemoryStateStore();
        PackState state = new PackState();
        state.ownership.put("mods/server-mod.jar", new PackState.OwnedFile(serverHash, 9));
        state.lastServerFiles.put("mods/server-mod.jar", serverHash);
        store.save(state);

        ModCatalogService service = new ModCatalogService(store, gameDir);
        List<ModEntry> entries = service.catalog(manifest("mods/server-mod.jar", serverHash));

        Map<String, ModEntry> byPath = new HashMap<>();
        entries.forEach(entry -> byPath.put(entry.path, entry));
        assertEquals(3, entries.size(), "показываются серверный мод и моды пользователя");
        assertEquals(ModStatus.CURRENT, byPath.get("mods/server-mod.jar").status);
        assertEquals(ModStatus.UNMANAGED, byPath.get("mods/user-mod.jar").status);
        assertEquals(ModStatus.UNMANAGED, byPath.get("mods/sub/extra.jar").status);
        assertTrue(byPath.get("mods/user-mod.jar").size > 0, "размер пользовательского мода известен");
    }

    @Test
    void protectionFlagIsStoredForUserMods(@TempDir Path gameDir) throws IOException {
        write(gameDir, "mods/user-mod.jar", "мой мод");
        InMemoryStateStore store = new InMemoryStateStore();
        ModCatalogService service = new ModCatalogService(store, gameDir);

        service.setProtected("mods/user-mod.jar", true);

        List<ModEntry> entries = service.catalog(manifest());
        assertEquals(1, entries.size());
        assertEquals(ModStatus.UNMANAGED, entries.get(0).status);
        assertTrue(entries.get(0).protectedByUser, "флажок защиты сохраняется");
        assertEquals(new HashSet<>(List.of("mods/user-mod.jar")), store.load().protectedPaths);
    }

    @Test
    void defaultManagedPathsCoverModsWhenServerSendsNoList(@TempDir Path gameDir) throws IOException {
        String hash = write(gameDir, "mods/gone.jar", "пропал с сервера");
        write(gameDir, "mods/user-mod.jar", "мой мод");

        PackState state = new PackState();
        state.ownership.put("mods/gone.jar", new PackState.OwnedFile(hash, 19));
        state.lastServerFiles.put("mods/gone.jar", hash);

        // Сервер не прислал managedPaths — управляемой считается стандартная папка mods.
        Manifest empty = manifest();
        assertEquals(SyncPlanner.DEFAULT_MANAGED_PATHS, SyncPlanner.managedPaths(empty));

        SyncPlan plan = SyncPlanner.plan(empty, HashUtils.hashPaths(gameDir, List.of("mods/gone.jar",
                "mods/user-mod.jar")), state);
        assertEquals(List.of("mods/gone.jar"), plan.remove.stream().map(file -> file.path).toList(),
                "удаляется только то, что ставил лаунчер и что пропало с сервера");
        assertTrue(plan.remove.stream().noneMatch(file -> file.path.equals("mods/user-mod.jar")),
                "мод пользователя не удаляется");
    }

    @Test
    void emptyModsDirectoryGivesEmptyCatalog(@TempDir Path gameDir) throws IOException {
        InMemoryStateStore store = new InMemoryStateStore();
        List<ModEntry> entries = new ModCatalogService(store, gameDir).catalog(manifest());
        assertTrue(entries.isEmpty());
        assertFalse(Files.exists(gameDir.resolve("mods")), "каталог не создаётся при чтении");
    }

    private static String write(Path gameDir, String relative, String content) throws IOException {
        Path file = gameDir.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return HashUtils.sha256(file);
    }

    private static Manifest manifest(String... pathAndHashPairs) {
        Manifest manifest = new Manifest();
        manifest.protocolVersion = 2;
        manifest.packVersion = "1.0";
        manifest.managedPaths = new ArrayList<>();
        manifest.files = new ArrayList<>();
        for (int i = 0; i + 1 < pathAndHashPairs.length; i += 2) {
            manifest.files.add(new ManifestFile(pathAndHashPairs[i], 0, pathAndHashPairs[i + 1]));
        }
        return manifest;
    }

    /** Состояние установки в памяти: тест не должен трогать файлы пользователя. */
    private static final class InMemoryStateStore implements StateStore {
        private PackState state = new PackState();

        @Override
        public PackState load() {
            return state;
        }

        @Override
        public void save(PackState value) {
            this.state = value;
        }
    }
}

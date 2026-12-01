package zoro.domain.policy;

import org.junit.jupiter.api.Test;
import zoro.domain.model.Manifest;
import zoro.domain.model.ManifestFile;
import zoro.domain.model.PackState;
import zoro.domain.model.SyncPlan;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SyncPlannerTest {
    private static final String HASH_A = "a".repeat(64);
    private static final String HASH_B = "b".repeat(64);
    private static final String HASH_C = "c".repeat(64);

    private static Manifest server(String... paths) {
        Manifest manifest = new Manifest();
        manifest.managedPaths = List.of("mods", "config");
        manifest.files = new java.util.ArrayList<>();
        for (String path : paths) {
            manifest.files.add(new ManifestFile(path, 1, HASH_A));
        }
        return manifest;
    }

    private static PackState stateWithOwnership(String path, String sha256) {
        PackState state = new PackState();
        state.ownership.put(path, new PackState.OwnedFile(sha256, 1));
        state.lastServerFiles.put(path, sha256);
        return state;
    }

    @Test
    void installsFileMissingOnDisk() {
        SyncPlan plan = SyncPlanner.plan(server("mods/a.jar"), Map.of(), new PackState());

        assertEquals(List.of("mods/a.jar"), plan.install.stream().map(f -> f.path).toList());
        assertTrue(plan.remove.isEmpty());
    }

    @Test
    void leavesMatchingFileUnchanged() {
        SyncPlan plan = SyncPlanner.plan(server("mods/a.jar"), Map.of("mods/a.jar", HASH_A), new PackState());

        assertEquals(1, plan.unchanged.size());
        assertTrue(plan.toDownload().isEmpty());
    }

    @Test
    void updatesFileInstalledByLauncher() {
        PackState state = stateWithOwnership("mods/a.jar", HASH_B);
        state.lastServerFiles.put("mods/a.jar", HASH_B);

        SyncPlan plan = SyncPlanner.plan(server("mods/a.jar"), Map.of("mods/a.jar", HASH_B), state);

        assertEquals(List.of("mods/a.jar"), plan.update.stream().map(f -> f.path).toList());
    }

    @Test
    void neverOverwritesFileModifiedByUser() {
        PackState state = stateWithOwnership("mods/a.jar", HASH_B);

        SyncPlan plan = SyncPlanner.plan(server("mods/a.jar"), Map.of("mods/a.jar", HASH_C), state);

        assertTrue(plan.toDownload().isEmpty(), "изменённый вручную файл не должен перекачиваться");
        assertEquals(List.of("mods/a.jar"), plan.conflicts.stream().map(f -> f.path).toList());
    }

    @Test
    void protectsFileFromUpdate() {
        PackState state = stateWithOwnership("mods/a.jar", HASH_B);
        state.protectedPaths.add("mods/a.jar");

        SyncPlan plan = SyncPlanner.plan(server("mods/a.jar"), Map.of("mods/a.jar", HASH_B), state);

        assertTrue(plan.toDownload().isEmpty());
        assertEquals(List.of("mods/a.jar"), plan.protectedFiles.stream().map(f -> f.path).toList());
    }

    @Test
    void removesFileThatDisappearedFromServer() {
        PackState state = stateWithOwnership("mods/old.jar", HASH_A);

        SyncPlan plan = SyncPlanner.plan(server("mods/a.jar"), Map.of("mods/old.jar", HASH_A), state);

        assertEquals(List.of("mods/old.jar"), plan.remove.stream().map(f -> f.path).toList());
    }

    @Test
    void neverRemovesUserFileOutsideOwnership() {
        SyncPlan plan = SyncPlanner.plan(server("mods/a.jar"), Map.of("mods/user-mod.jar", HASH_C), new PackState());

        assertTrue(plan.remove.isEmpty(), "файлы пользователя удалять нельзя");
        assertEquals(List.of("mods/a.jar"), plan.install.stream().map(f -> f.path).toList());
    }

    @Test
    void neverRemovesOwnedFileNeverSeenOnServer() {
        PackState state = new PackState();
        state.ownership.put("mods/manual.jar", new PackState.OwnedFile(HASH_A, 1));

        SyncPlan plan = SyncPlanner.plan(server("mods/a.jar"), Map.of("mods/manual.jar", HASH_A), state);

        assertTrue(plan.remove.isEmpty());
    }

    @Test
    void neverRemovesFileOutsideManagedPaths() {
        PackState state = stateWithOwnership("options.txt", HASH_A);

        SyncPlan plan = SyncPlanner.plan(server("mods/a.jar"), Map.of("options.txt", HASH_A), state);

        assertTrue(plan.remove.isEmpty(), "файлы вне managedPaths не удаляются");
    }

    @Test
    void neverRemovesLocallyModifiedFileJustReportsConflict() {
        PackState state = stateWithOwnership("mods/old.jar", HASH_A);

        SyncPlan plan = SyncPlanner.plan(server("mods/a.jar"), Map.of("mods/old.jar", HASH_C), state);

        assertTrue(plan.remove.isEmpty());
        assertEquals(List.of("mods/old.jar"), plan.conflicts.stream().map(f -> f.path).toList());
    }

    @Test
    void protectedFileIsNotRemovedEvenIfDisappearedFromServer() {
        PackState state = stateWithOwnership("mods/old.jar", HASH_A);
        state.protectedPaths.add("mods/old.jar");

        SyncPlan plan = SyncPlanner.plan(server("mods/a.jar"), Map.of("mods/old.jar", HASH_A), state);

        assertTrue(plan.remove.isEmpty());
        assertEquals(List.of("mods/old.jar"), plan.protectedFiles.stream().map(f -> f.path).toList());
    }

    @Test
    void missingProtectedFileIsReinstalledLikeAnyOther() {
        PackState state = new PackState();
        state.protectedPaths.add("mods/a.jar");

        SyncPlan plan = SyncPlanner.plan(server("mods/a.jar"), Map.of(), state);

        assertEquals(List.of("mods/a.jar"), plan.install.stream().map(f -> f.path).toList());
    }
}

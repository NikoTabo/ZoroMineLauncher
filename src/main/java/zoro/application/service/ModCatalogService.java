package zoro.application.service;

import zoro.application.ports.StateStore;
import zoro.domain.model.Manifest;
import zoro.domain.model.ManifestFile;
import zoro.domain.model.ModEntry;
import zoro.domain.model.ModStatus;
import zoro.domain.model.PackState;
import zoro.domain.policy.PathGuard;
import zoro.domain.policy.SyncPlanner;
import zoro.util.DiskScanner;
import zoro.util.HashUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Строит список управляемых файлов (модов) со статусами для окна «Моды» и хранит флаги защиты.
 */
public class ModCatalogService {
    private final StateStore stateStore;
    private final Path root;

    public ModCatalogService(StateStore stateStore, Path root) {
        this.stateStore = stateStore;
        this.root = root;
    }

    public List<ModEntry> catalog(Manifest server) throws IOException {
        PackState state = stateStore.load();
        List<String> managedPaths = SyncPlanner.managedPaths(server);

        // Показываем всё содержимое управляемых папок, а не только серверные файлы: пользователь
        // должен видеть свои моды и решать, защищать ли их от обновления и удаления.
        Set<String> diskFiles = DiskScanner.listFiles(root, managedPaths);
        Map<String, String> disk = HashUtils.hashPaths(root, candidates(server, state, diskFiles));

        List<ModEntry> entries = new ArrayList<>();
        Set<String> shown = new HashSet<>();

        List<ManifestFile> serverFiles = new ArrayList<>();
        for (ManifestFile file : server.files) {
            if (SyncPlanner.isInManagedPath(file.path, managedPaths)) {
                serverFiles.add(file);
            }
        }
        for (ManifestFile file : serverFiles) {
            shown.add(file.path);
            entries.add(entryForServerFile(file, disk, state));
        }

        for (Map.Entry<String, PackState.OwnedFile> owned : state.ownership.entrySet()) {
            String path = owned.getKey();
            if (shown.contains(path)
                    || !state.lastServerFiles.containsKey(path)
                    || !SyncPlanner.isInManagedPath(path, managedPaths)) {
                continue;
            }
            shown.add(path);
            boolean protectedByUser = state.protectedPaths.contains(path);
            entries.add(new ModEntry(path, ModStatus.REMOVED_FROM_SERVER, protectedByUser,
                    owned.getValue().size, owned.getValue().sha256));
        }

        // Файлы, которых нет ни на сервере, ни в реестре владения — моды самого пользователя.
        List<String> unmanaged = new ArrayList<>();
        for (String path : diskFiles) {
            if (!shown.contains(path)) {
                unmanaged.add(path);
            }
        }
        for (String path : unmanaged) {
            entries.add(new ModEntry(path, ModStatus.UNMANAGED,
                    state.protectedPaths.contains(path), fileSize(path), null));
        }

        entries.sort(Comparator.comparing(entry -> entry.path));
        return entries;
    }

    private long fileSize(String relative) {
        try {
            return Files.size(PathGuard.resolveInRoot(root, relative));
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    /** Пути, которые стоит хэшировать: файлы на диске, серверный манифест и реестр владения. */
    private static Set<String> candidates(Manifest server, PackState state, Set<String> diskFiles) {
        Set<String> paths = new HashSet<>(diskFiles);
        paths.addAll(state.ownership.keySet());
        for (ManifestFile file : server.files) {
            paths.add(file.path);
        }
        return paths;
    }

    public void setProtected(String path, boolean value) {
        PackState state = stateStore.load();
        if (value) {
            state.protectedPaths.add(path);
        } else {
            state.protectedPaths.remove(path);
        }
        stateStore.save(state);
    }

    private ModEntry entryForServerFile(ManifestFile file, Map<String, String> disk, PackState state) {
        boolean protectedByUser = state.protectedPaths.contains(file.path);
        String local = disk.get(file.path);

        ModStatus status;
        if (local == null) {
            status = ModStatus.MISSING;
        } else if (local.equalsIgnoreCase(file.sha256)) {
            status = ModStatus.CURRENT;
        } else if (protectedByUser) {
            status = ModStatus.PROTECTED;
        } else {
            PackState.OwnedFile owned = state.ownership.get(file.path);
            status = (owned != null && local.equalsIgnoreCase(owned.sha256))
                    ? ModStatus.UPDATE_AVAILABLE
                    : ModStatus.CONFLICT;
        }
        return new ModEntry(file.path, status, protectedByUser, file.size, file.sha256);
    }
}

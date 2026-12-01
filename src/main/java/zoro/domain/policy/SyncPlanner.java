package zoro.domain.policy;

import zoro.domain.model.Manifest;
import zoro.domain.model.ManifestFile;
import zoro.domain.model.PackState;
import zoro.domain.model.PlannedFile;
import zoro.domain.model.SyncAction;
import zoro.domain.model.SyncPlan;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Чистая логика планирования синхронизации. Не выполняет I/O.
 *
 * <p>Ключевой принцип безопасности: файл удаляется автоматически только если он есть в реестре
 * владения (лаунчер его ставил), присутствовал в прошлом серверном снимке, пропал из нового
 * манифеста, лежит в {@code managedPaths}, не защищён пользователем и на диске не изменялся.
 * Пользовательские файлы вне реестра владения не трогаются никогда.
 */
public final class SyncPlanner {
    /**
     * Папки, которыми лаунчер распоряжается, если сервер не прислал {@code managedPaths}.
     * Сюда попадают только файлы, которые лаунчер сам поставил и которые пропали из манифеста:
     * пользовательские моды не удаляются никогда.
     */
    public static final List<String> DEFAULT_MANAGED_PATHS = List.of("mods");

    private SyncPlanner() {
    }

    /** Управляемые папки манифеста; при пустом списке — {@link #DEFAULT_MANAGED_PATHS}. */
    public static List<String> managedPaths(Manifest server) {
        if (server == null || server.managedPaths == null || server.managedPaths.isEmpty()) {
            return DEFAULT_MANAGED_PATHS;
        }
        return server.managedPaths;
    }

    public static SyncPlan plan(Manifest server, Map<String, String> diskHashes, PackState state) {
        SyncPlan plan = new SyncPlan();
        List<String> managedPaths = managedPaths(server);
        Set<String> serverPaths = new HashSet<>();

        for (ManifestFile serverFile : server.files) {
            serverPaths.add(serverFile.path);
            decideForServerFile(serverFile, diskHashes, state, plan);
        }

        decideRemovals(serverPaths, managedPaths, diskHashes, state, plan);
        return plan;
    }

    private static void decideForServerFile(ManifestFile serverFile,
                                            Map<String, String> diskHashes,
                                            PackState state,
                                            SyncPlan plan) {
        String local = diskHashes.get(serverFile.path);
        if (local == null) {
            plan.install.add(new PlannedFile(serverFile.path, SyncAction.INSTALL, serverFile));
            return;
        }
        if (local.equalsIgnoreCase(serverFile.sha256)) {
            plan.unchanged.add(new PlannedFile(serverFile.path, SyncAction.UNCHANGED, serverFile));
            return;
        }
        if (state.protectedPaths.contains(serverFile.path)) {
            plan.protectedFiles.add(new PlannedFile(serverFile.path, SyncAction.PROTECTED, serverFile));
            return;
        }
        PackState.OwnedFile owned = state.ownership.get(serverFile.path);
        if (owned != null && local.equalsIgnoreCase(owned.sha256)) {
            // Локальная копия не менялась с момента установки лаунчером — можно обновлять.
            plan.update.add(new PlannedFile(serverFile.path, SyncAction.UPDATE, serverFile));
        } else {
            // Либо пользователь изменил установленный файл, либо это чужой файл на серверном пути.
            plan.conflicts.add(new PlannedFile(serverFile.path, SyncAction.CONFLICT, serverFile));
        }
    }

    private static void decideRemovals(Set<String> serverPaths,
                                       List<String> managedPaths,
                                       Map<String, String> diskHashes,
                                       PackState state,
                                       SyncPlan plan) {
        for (Map.Entry<String, PackState.OwnedFile> entry : state.ownership.entrySet()) {
            String path = entry.getKey();
            if (serverPaths.contains(path)) {
                continue;
            }
            // Удаляем только то, что когда-то приходило с сервера.
            if (!state.lastServerFiles.containsKey(path)) {
                continue;
            }
            if (!isInManagedPath(path, managedPaths)) {
                continue;
            }
            if (state.protectedPaths.contains(path)) {
                plan.protectedFiles.add(new PlannedFile(path, SyncAction.PROTECTED, null));
                continue;
            }
            String local = diskHashes.get(path);
            if (local == null) {
                continue; // уже нет на диске — просто забудем запись при применении плана
            }
            if (!local.equalsIgnoreCase(entry.getValue().sha256)) {
                plan.conflicts.add(new PlannedFile(path, SyncAction.CONFLICT, null));
                continue;
            }
            plan.remove.add(new PlannedFile(path, SyncAction.REMOVE, null));
        }
    }

    /** Путь считается управляемым, если его верхний сегмент есть в managedPaths. */
    public static boolean isInManagedPath(String path, List<String> managedPaths) {
        if (managedPaths == null || managedPaths.isEmpty()) {
            return false;
        }
        int slash = path.indexOf('/');
        String topLevel = slash < 0 ? path : path.substring(0, slash);
        for (String managed : managedPaths) {
            if (managed != null && managed.equals(topLevel)) {
                return true;
            }
        }
        return false;
    }
}

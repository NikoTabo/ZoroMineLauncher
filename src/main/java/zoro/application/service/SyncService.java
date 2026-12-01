package zoro.application.service;

import zoro.application.CancellationToken;
import zoro.application.ProgressReporter;
import zoro.application.SyncPhase;
import zoro.application.ports.StateStore;
import zoro.application.ports.UpdateServerClient;
import zoro.domain.LauncherException;
import zoro.domain.model.Manifest;
import zoro.domain.model.ManifestFile;
import zoro.domain.model.PackState;
import zoro.domain.model.PlannedFile;
import zoro.domain.model.SyncPlan;
import zoro.domain.policy.PathGuard;
import zoro.domain.policy.SyncPlanner;
import zoro.util.HashUtils;
import zoro.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Оркестрация синхронизации сборки: планирование, загрузка, безопасное удаление и учёт владения.
 * Не знает ничего о JavaFX и о конкретном транспорте — зависит только от портов.
 */
public class SyncService {
    private final UpdateServerClient client;
    private final StateStore stateStore;
    private final Path root;

    public SyncService(UpdateServerClient client, StateStore stateStore, Path root) {
        this.client = client;
        this.stateStore = stateStore;
        this.root = root;
    }

    public Manifest fetchServerManifest() throws IOException {
        return client.fetchManifest();
    }

    public SyncPlan plan(Manifest server) throws IOException {
        PathGuard.validateManifest(server);
        PackState state = stateStore.load();
        Map<String, String> disk = HashUtils.hashPaths(root, candidates(server, state));
        return SyncPlanner.plan(server, disk, state);
    }

    /** Пути, которые стоит хэшировать: серверные файлы и всё, что лаунчер когда-либо ставил. */
    private static Set<String> candidates(Manifest server, PackState state) {
        Set<String> paths = new HashSet<>(state.ownership.keySet());
        for (ManifestFile file : server.files) {
            paths.add(file.path);
        }
        return paths;
    }

    public void apply(Manifest server, SyncPlan plan, ProgressReporter progress, CancellationToken token)
            throws IOException {
        PathGuard.validateManifest(server);
        PackState state = stateStore.load();

        try {
            downloadFiles(plan.toDownload(), state, progress, token);
            if (token.isCancelled()) {
                progress.phase(SyncPhase.CANCELED);
                return;
            }

            adoptUnchanged(plan, state);

            progress.phase(SyncPhase.DELETING);
            deleteRemoved(plan, state, progress, token);
            if (token.isCancelled()) {
                progress.phase(SyncPhase.CANCELED);
                return;
            }

            state.lastServerFiles = snapshot(server);
            state.appliedPackVersion = server.packVersion;
        } finally {
            stateStore.save(state);
        }

        progress.phase(SyncPhase.FINISHED);
    }

    private void downloadFiles(List<PlannedFile> downloads,
                               PackState state,
                               ProgressReporter progress,
                               CancellationToken token) throws IOException {
        if (downloads.isEmpty()) {
            return;
        }
        progress.phase(SyncPhase.DOWNLOADING);
        List<ManifestFile> files = new ArrayList<>(downloads.size());
        for (PlannedFile planned : downloads) {
            files.add(planned.serverFile);
        }

        final int total = files.size();
        final int[] done = {0};
        client.fetchFiles(files, new UpdateServerClient.FileConsumer() {
            @Override
            public void accept(ManifestFile file, InputStream content) throws IOException {
                if (token.isCancelled()) {
                    return;
                }
                installFile(file, content);
                state.ownership.put(file.path, new PackState.OwnedFile(file.sha256, file.size));
                done[0]++;
                progress.progress((double) done[0] / total);
            }

            @Override
            public void missing(ManifestFile file) {
                Log.warn("Сервер не отдал файл: " + file.path);
            }
        });
    }

    private void adoptUnchanged(SyncPlan plan, PackState state) {
        // Файлы, совпадающие с сервером, безопасно считать управляемыми лаунчером.
        for (PlannedFile planned : plan.unchanged) {
            ManifestFile file = planned.serverFile;
            state.ownership.put(file.path, new PackState.OwnedFile(file.sha256, file.size));
        }
    }

    private void deleteRemoved(SyncPlan plan, PackState state, ProgressReporter progress, CancellationToken token)
            throws IOException {
        int total = plan.remove.size();
        if (total == 0) {
            return;
        }
        int done = 0;
        for (PlannedFile planned : plan.remove) {
            if (token.isCancelled()) {
                return;
            }
            deleteFile(planned.path);
            state.ownership.remove(planned.path);
            done++;
            progress.progress((double) done / total);
        }
    }

    private void installFile(ManifestFile file, InputStream content) throws IOException {
        Path target = PathGuard.resolveInRoot(root, file.path);
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try (OutputStream out = Files.newOutputStream(tmp,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            content.transferTo(out);
        }
        String hash = HashUtils.sha256(tmp);
        if (!hash.equalsIgnoreCase(file.sha256)) {
            Files.deleteIfExists(tmp);
            throw new LauncherException("Хэш не совпал после загрузки: " + file.path);
        }
        moveIntoPlace(tmp, target);
    }

    private static void moveIntoPlace(Path tmp, Path target) throws IOException {
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void deleteFile(String relative) throws IOException {
        Path target = PathGuard.resolveInRoot(root, relative);
        Files.deleteIfExists(target);
        deleteEmptyParents(target.getParent());
    }

    private void deleteEmptyParents(Path directory) throws IOException {
        Path normalizedRoot = root.toAbsolutePath().normalize();
        Path current = directory;
        while (current != null && !current.equals(normalizedRoot) && Files.isDirectory(current)) {
            try (Stream<Path> children = Files.list(current)) {
                if (children.findAny().isPresent()) {
                    break;
                }
            }
            Files.delete(current);
            current = current.getParent();
        }
    }

    private static Map<String, String> snapshot(Manifest server) {
        Map<String, String> snapshot = new HashMap<>();
        for (ManifestFile file : server.files) {
            snapshot.put(file.path, file.sha256);
        }
        return snapshot;
    }
}

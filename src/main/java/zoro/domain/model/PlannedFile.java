package zoro.domain.model;

/**
 * Один файл в плане синхронизации с результирующим действием.
 */
public class PlannedFile {
    public final String path;
    public final SyncAction action;
    /** Серверная запись. null для действия {@link SyncAction#REMOVE}. */
    public final ManifestFile serverFile;

    public PlannedFile(String path, SyncAction action, ManifestFile serverFile) {
        this.path = path;
        this.action = action;
        this.serverFile = serverFile;
    }

    @Override
    public String toString() {
        return action + " " + path;
    }
}

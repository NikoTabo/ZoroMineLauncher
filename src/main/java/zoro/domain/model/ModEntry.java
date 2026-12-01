package zoro.domain.model;

/**
 * Строка для окна «Моды».
 */
public class ModEntry {
    public final String path;
    public final ModStatus status;
    public final boolean protectedByUser;
    public final long size;
    public final String sha256;

    public ModEntry(String path, ModStatus status, boolean protectedByUser, long size, String sha256) {
        this.path = path;
        this.status = status;
        this.protectedByUser = protectedByUser;
        this.size = size;
        this.sha256 = sha256;
    }
}

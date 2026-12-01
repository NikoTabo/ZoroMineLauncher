package zoro.domain.model;

import java.util.Objects;

/**
 * Запись о файле сборки: относительный путь, размер, SHA-256.
 */
public class ManifestFile {
    public String path;
    public long size;
    public String sha256;

    public ManifestFile() {
    }

    public ManifestFile(String path, long size, String sha256) {
        this.path = path;
        this.size = size;
        this.sha256 = sha256;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ManifestFile other)) return false;
        return Objects.equals(path, other.path);
    }

    @Override
    public int hashCode() {
        return Objects.hash(path);
    }
}

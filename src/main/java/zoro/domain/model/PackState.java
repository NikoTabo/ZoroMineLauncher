package zoro.domain.model;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Долговременное состояние установки: реестр владения и снимок прошлого серверного манифеста.
 * Является единственным источником правды о том, какие файлы лаунчер реально ставил.
 */
public class PackState {
    /** path -> файл, который лаунчер установил (реестр владения = "база модов с сервера"). */
    public Map<String, OwnedFile> ownership = new HashMap<>();
    /** path -> sha256 из последнего успешно применённого серверного манифеста. */
    public Map<String, String> lastServerFiles = new HashMap<>();
    /** Пути, защищённые пользователем от обновления/удаления. */
    public Set<String> protectedPaths = new HashSet<>();
    /** Версия сборки, применённой последней. */
    public String appliedPackVersion;

    public static class OwnedFile {
        public String sha256;
        public long size;

        public OwnedFile() {
        }

        public OwnedFile(String sha256, long size) {
            this.sha256 = sha256;
            this.size = size;
        }
    }
}

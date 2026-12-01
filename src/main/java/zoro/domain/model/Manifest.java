package zoro.domain.model;

import java.util.List;

/**
 * Манифест сборки. Приходит с сервера (десериализуется Gson-ом) и хранится локально в состоянии.
 */
public class Manifest {
    /** Версия протокола обмена. 1 — legacy (без пер-файлового обрамления), 2 — framed. */
    public int protocolVersion = 1;
    /** Версия сборки. */
    public String packVersion;
    /** Версия лаунчера/лоадера, с которой совместим клиент. */
    public String loaderVersion;
    public String forgeVersionId;
    public String vanillaVersionId;
    /** Пути, которыми управляет лаунчер (например, "mods"). */
    public List<String> managedPaths;
    /** Список файлов сборки. */
    public List<ManifestFile> files;
}

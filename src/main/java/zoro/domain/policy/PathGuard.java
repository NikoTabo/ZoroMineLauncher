package zoro.domain.policy;

import zoro.domain.LauncherException;
import zoro.domain.model.Manifest;
import zoro.domain.model.ManifestFile;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/**
 * Валидация путей и содержимого манифеста. Защищает от абсолютных путей, выхода за корень
 * («..»), дубликатов и некорректных хэшей/размеров.
 */
public final class PathGuard {
    public static final int MAX_FILES = 200_000;
    public static final long MAX_FILE_SIZE = 4L * 1024 * 1024 * 1024; // 4 ГиБ
    private static final int MAX_PATH_LENGTH = 512;
    private static final String SHA256_PATTERN = "[a-fA-F0-9]{64}";

    private PathGuard() {
    }

    /** Приводит путь к нормализованному виду (прямые слэши) и проверяет его корректность. */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new LauncherException("Пустой путь в манифесте");
        }
        String p = raw.replace('\\', '/');
        if (p.startsWith("/") || p.matches("(?i)^[a-z]:.*")) {
            throw new LauncherException("Абсолютный путь в манифесте: " + raw);
        }
        if (p.indexOf('\0') >= 0) {
            throw new LauncherException("Недопустимый символ в пути: " + raw);
        }
        for (String part : p.split("/")) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                throw new LauncherException("Некорректный путь в манифесте: " + raw);
            }
        }
        if (p.length() > MAX_PATH_LENGTH) {
            throw new LauncherException("Слишком длинный путь в манифесте: " + raw);
        }
        return p;
    }

    /** Безопасно разрешает относительный путь внутри корня игры. */
    public static Path resolveInRoot(Path root, String relative) {
        Path normalizedRoot = root.toAbsolutePath().normalize();
        Path resolved = normalizedRoot.resolve(relative).normalize();
        if (!resolved.startsWith(normalizedRoot)) {
            throw new LauncherException("Путь выходит за пределы папки игры: " + relative);
        }
        return resolved;
    }

    /** Проверяет серверный манифест целиком перед изменением файлов на диске. */
    public static void validateManifest(Manifest manifest) {
        if (manifest == null) {
            throw new LauncherException("Манифест отсутствует");
        }
        if (manifest.files == null) {
            throw new LauncherException("Манифест не содержит списка файлов");
        }
        if (manifest.files.size() > MAX_FILES) {
            throw new LauncherException("Слишком много файлов в манифесте: " + manifest.files.size());
        }
        Set<String> seen = new HashSet<>();
        for (ManifestFile file : manifest.files) {
            if (file == null) {
                throw new LauncherException("Некорректная запись файла в манифесте");
            }
            String path = normalize(file.path);
            if (!seen.add(path)) {
                throw new LauncherException("Дубликат пути в манифесте: " + path);
            }
            if (file.size < 0 || file.size > MAX_FILE_SIZE) {
                throw new LauncherException("Некорректный размер файла: " + file.path);
            }
            if (file.sha256 == null || !file.sha256.matches(SHA256_PATTERN)) {
                throw new LauncherException("Некорректный хэш файла: " + file.path);
            }
        }
    }
}

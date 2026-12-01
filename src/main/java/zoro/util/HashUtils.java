package zoro.util;

import zoro.domain.policy.PathGuard;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Вычисление SHA-256 для файлов.
 */
public final class HashUtils {
    private static final int BUFFER_SIZE = 64 * 1024; // 64 КБ

    private HashUtils() {
    }

    public static String sha256(File file) throws IOException {
        return sha256(file.toPath());
    }

    public static String sha256(Path path) throws IOException {
        MessageDigest digest = newDigest();
        try (InputStream in = Files.newInputStream(path)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return toHex(digest.digest());
    }

    public static String sha256(byte[] data) {
        return toHex(newDigest().digest(data));
    }

    /**
     * Параллельно хэширует указанные относительные пути под {@code root}; отсутствующие файлы и
     * некорректные пути пропускаются. Позволяет не сканировать всю папку игры целиком.
     */
    public static Map<String, String> hashPaths(Path root, Collection<String> relativePaths) {
        Map<String, String> result = new ConcurrentHashMap<>();
        relativePaths.parallelStream().forEach(relative -> {
            try {
                Path path = PathGuard.resolveInRoot(root, relative);
                if (Files.isRegularFile(path)) {
                    result.put(relative, sha256(path));
                }
            } catch (IOException e) {
                throw new UncheckedIOException("Не удалось прочитать " + relative, e);
            } catch (RuntimeException ignored) {
                // некорректный путь из устаревшего состояния — пропускаем
            }
        });
        return new HashMap<>(result);
    }

    private static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 не поддерживается", e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}

package zoro.util;

import zoro.domain.policy.PathGuard;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Просмотр содержимого папок игры. В отличие от {@link HashUtils} не хэширует файлы —
 * используется окном «Моды», которому нужен полный список файлов, включая пользовательские.
 */
public final class DiskScanner {
    /** Незавершённые загрузки лаунчера: в списке модов им делать нечего. */
    private static final String TEMP_SUFFIX = ".tmp";

    private DiskScanner() {
    }

    /**
     * Возвращает относительные пути (прямые слэши) всех файлов в указанных папках.
     * Отсутствующие папки и символические ссылки пропускаются.
     */
    public static Set<String> listFiles(Path root, Collection<String> directories) {
        Set<String> result = new LinkedHashSet<>();
        if (directories == null) {
            return result;
        }
        Path normalizedRoot = root.toAbsolutePath().normalize();
        for (String directory : directories) {
            if (directory == null || directory.isBlank()) {
                continue;
            }
            Path base;
            try {
                base = PathGuard.resolveInRoot(root, directory);
            } catch (RuntimeException ignored) {
                continue; // некорректная запись в managedPaths — пропускаем
            }
            if (!Files.isDirectory(base)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(base)) {
                walk.filter(Files::isRegularFile)
                        .filter(Files::isReadable)
                        .filter(path -> !path.getFileName().toString().endsWith(TEMP_SUFFIX))
                        .forEach(path -> {
                            Path relative = normalizedRoot.relativize(path.toAbsolutePath().normalize());
                            result.add(relative.toString().replace('\\', '/'));
                        });
            } catch (IOException ignored) {
                // папка недоступна — просто не показываем её содержимое
            }
        }
        return result;
    }
}

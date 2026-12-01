package zoro.domain.policy;

import zoro.domain.LauncherException;
import zoro.domain.model.Manifest;

import java.util.ArrayList;
import java.util.List;

/**
 * Проверка совместимости серверного манифеста с текущим лаунчером.
 * <p>
 * Один лаунчер обслуживает и Forge-, и NeoForge-серверы, поэтому версии сравниваются
 * по числовым сегментам, а не строкой: серверу с {@code loaderVersion = "2.2"} подходит
 * лаунчер {@code "2.3"}, а суффиксы вроде {@code "(neo)"} на сравнение не влияют.
 */
public final class Compatibility {
    private Compatibility() {
    }

    public static void requireCompatible(Manifest server, String launcherVersion) {
        if (server == null) {
            throw new LauncherException("Манифест не соответствует стандарту");
        }
        String required = server.loaderVersion;
        if (required == null || required.isBlank()) {
            return;
        }
        if (compare(launcherVersion, required) < 0) {
            throw new LauncherException(
                    "Неподходящая версия лаунчера, необходима версия: " + required);
        }
    }

    /** {@code -1}, {@code 0} или {@code 1}: сравнение версий по числовым сегментам. */
    static int compare(String left, String right) {
        List<Integer> a = segments(left);
        List<Integer> b = segments(right);
        if (a.isEmpty() || b.isEmpty()) {
            // Нестандартные метки версий сравниваем как есть.
            return String.valueOf(left).equals(String.valueOf(right)) ? 0 : -1;
        }
        int size = Math.max(a.size(), b.size());
        for (int i = 0; i < size; i++) {
            int x = i < a.size() ? a.get(i) : 0;
            int y = i < b.size() ? b.get(i) : 0;
            if (x != y) {
                return Integer.compare(x, y);
            }
        }
        return 0;
    }

    private static List<Integer> segments(String version) {
        List<Integer> result = new ArrayList<>();
        if (version == null) {
            return result;
        }
        for (String part : version.split("[^0-9]+")) {
            if (part.isEmpty()) {
                continue;
            }
            try {
                result.add(Integer.parseInt(part));
            } catch (NumberFormatException ignored) {
                // Слишком длинный сегмент — для версии лаунчера несущественно.
            }
        }
        return result;
    }
}

package zoro.infrastructure.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Записывает аргументы в файл формата @argfile для Java, корректно квотируя значения с пробелами.
 */
public final class ArgsFileWriter {
    private ArgsFileWriter() {
    }

    public static void write(Path file, java.util.List<String> args) throws IOException {
        Files.createDirectories(file.getParent());
        StringBuilder builder = new StringBuilder();
        for (String arg : args) {
            builder.append(quote(arg)).append(System.lineSeparator());
        }
        Files.writeString(file, builder.toString(), StandardCharsets.UTF_8);
    }

    static String quote(String arg) {
        if (arg != null && !arg.isEmpty() && arg.matches("[^\\s\"'#\\\\]+")) {
            return arg;
        }
        StringBuilder builder = new StringBuilder("\"");
        String value = arg == null ? "" : arg;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' || c == '"') {
                builder.append('\\');
            }
            builder.append(c);
        }
        builder.append('"');
        return builder.toString();
    }
}

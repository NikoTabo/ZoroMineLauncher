package zoro.infrastructure.launch;

import zoro.domain.LauncherException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Запуск игры встроенным runtime игры: {@code <игра>/runtime/bin/java.exe @versions/args.txt}.
 */
public class JavaProcessLauncher {

    public Process launch(Path gameDir, Path argsFile) throws IOException {
        Path javaExecutable = gameDir.resolve("runtime").resolve("bin").resolve(javaExecutableName());
        if (!Files.exists(javaExecutable)) {
            throw new LauncherException("Java не найдена: " + javaExecutable);
        }
        ProcessBuilder builder = new ProcessBuilder(
                javaExecutable.toString(),
                "@" + argsFile.toAbsolutePath());
        builder.directory(gameDir.toFile());
        builder.inheritIO();
        return builder.start();
    }

    private static String javaExecutableName() {
        String os = System.getProperty("os.name").toLowerCase();
        return os.contains("win") ? "java.exe" : "java";
    }
}

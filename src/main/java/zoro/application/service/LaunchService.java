package zoro.application.service;

import zoro.domain.LauncherException;
import zoro.infrastructure.launch.ArgsBuilder;
import zoro.infrastructure.launch.ArgsFileWriter;
import zoro.infrastructure.launch.JavaProcessLauncher;
import zoro.infrastructure.launch.ResolvedVersion;
import zoro.infrastructure.launch.VersionResolver;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Единая точка запуска игры для Forge и NeoForge: всё определяется version-JSON, а не веткой кода.
 */
public class LaunchService {

    public Process launch(LaunchRequest request) throws IOException {
        String loaderId = request.manifest.forgeVersionId;
        String vanillaId = request.manifest.vanillaVersionId;
        if (loaderId == null || vanillaId == null) {
            throw new LauncherException("В манифесте не указаны версии загрузчика/игры");
        }

        Path gameDir = request.gameDir;
        VersionResolver resolver = new VersionResolver(gameDir.resolve("versions"));
        ResolvedVersion version = resolver.resolve(loaderId);

        Map<String, String> vars = ArgsBuilder.baseVars(request.username);
        ArgsBuilder builder = new ArgsBuilder(gameDir);
        List<String> args = builder.build(version, loaderId, vanillaId, vars,
                request.ramMb, request.serverHost);

        Path argsFile = gameDir.resolve("versions").resolve("args.txt");
        ArgsFileWriter.write(argsFile, args);
        return new JavaProcessLauncher().launch(gameDir, argsFile);
    }
}

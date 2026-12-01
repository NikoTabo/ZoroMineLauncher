package zoro.application.service;

import zoro.domain.model.Manifest;

import java.nio.file.Path;

/**
 * Параметры запуска игры.
 */
public class LaunchRequest {
    public final Manifest manifest;
    public final Path gameDir;
    public final String username;
    public final int ramMb;
    public final String serverHost;

    public LaunchRequest(Manifest manifest, Path gameDir, String username, int ramMb,
                         String serverHost) {
        this.manifest = manifest;
        this.gameDir = gameDir;
        this.username = username;
        this.ramMb = ramMb;
        this.serverHost = serverHost;
    }
}

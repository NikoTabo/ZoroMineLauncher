package zoro.config;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Неизменяемые настройки приложения.
 */
public final class AppSettings {
    /**
     * Версия лаунчера. Сверяется с {@code loaderVersion} серверного манифеста по числовым сегментам:
     * серверу подходит любой лаунчер не старше требуемой версии, поэтому один клиент обслуживает
     * и Forge-, и NeoForge-серверы.
     */
    public static final String LAUNCHER_VERSION = "2.3";
    public static final String DEFAULT_SERVER_IP = "TheCultOfAnger1.minerent.io";
    public static final int DEFAULT_PORT = 31367;
    public static final int DEFAULT_RAM_MB = 6144;

    private final Path minecraftFolder;
    private final String serverIp;
    private final int port;
    private final int ramMb;
    private final String nickname;

    public AppSettings(Path minecraftFolder, String serverIp, int port, int ramMb, String nickname) {
        this.minecraftFolder = minecraftFolder;
        this.serverIp = serverIp;
        this.port = port;
        this.ramMb = ramMb;
        this.nickname = nickname;
    }

    public static AppSettings defaults() {
        Path mc = Paths.get(System.getProperty("user.home"), "AppData", "Roaming", ".minecraft");
        return new AppSettings(mc, DEFAULT_SERVER_IP, DEFAULT_PORT, DEFAULT_RAM_MB, "Player");
    }

    public Path minecraftFolder() {
        return minecraftFolder;
    }

    public String serverIp() {
        return serverIp;
    }

    public int port() {
        return port;
    }

    public int ramMb() {
        return ramMb;
    }

    public String nickname() {
        return nickname;
    }

    public AppSettings withMinecraftFolder(Path value) {
        return new AppSettings(value, serverIp, port, ramMb, nickname);
    }

    public AppSettings withServer(String ip, int value) {
        return new AppSettings(minecraftFolder, ip, value, ramMb, nickname);
    }

    public AppSettings withRam(int value) {
        return new AppSettings(minecraftFolder, serverIp, port, value, nickname);
    }

    public AppSettings withNickname(String value) {
        return new AppSettings(minecraftFolder, serverIp, port, ramMb, value);
    }
}

package zoro.infrastructure.fs;

import zoro.application.ports.SettingsStore;
import zoro.config.AppSettings;
import zoro.domain.LauncherException;
import zoro.util.Log;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Хранит настройки в {@code %USERPROFILE%/documents/ZoroInc/config.txt} (properties).
 */
public class PropertiesSettingsStore implements SettingsStore {
    private final Path file;

    public PropertiesSettingsStore() {
        this(Paths.get(System.getProperty("user.home"), "documents", "ZoroInc", "config.txt"));
    }

    public PropertiesSettingsStore(Path file) {
        this.file = file;
    }

    @Override
    public AppSettings load() {
        if (!Files.exists(file)) {
            AppSettings defaults = AppSettings.defaults();
            save(defaults);
            return defaults;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            Properties props = new Properties();
            props.load(reader);
            return fromProperties(props);
        } catch (IOException | RuntimeException e) {
            Log.warn("Повреждённый config.txt, восстанавливаю значения по умолчанию: " + e.getMessage());
            AppSettings defaults = AppSettings.defaults();
            save(defaults);
            return defaults;
        }
    }

    @Override
    public void save(AppSettings settings) {
        Properties props = new Properties();
        props.setProperty("minecraft_folder", settings.minecraftFolder().toString());
        props.setProperty("server_ip", settings.serverIp());
        props.setProperty("port", String.valueOf(settings.port()));
        props.setProperty("ram", String.valueOf(settings.ramMb()));
        props.setProperty("nickname", settings.nickname() == null ? "Player" : settings.nickname());
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file)) {
                props.store(writer, "Configuration application");
            }
        } catch (IOException e) {
            throw new LauncherException("Не удалось сохранить настройки: " + e.getMessage(), e);
        }
    }

    private static AppSettings fromProperties(Properties props) {
        String folder = props.getProperty("minecraft_folder");
        String ip = props.getProperty("server_ip");
        String portRaw = props.getProperty("port");
        if (folder == null || ip == null || portRaw == null) {
            throw new IllegalArgumentException("Некоторые параметры отсутствуют в config.txt");
        }
        int port;
        try {
            port = Integer.parseInt(portRaw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("port не является числом: " + portRaw);
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("port вне диапазона 1-65535: " + port);
        }
        int ram = AppSettings.DEFAULT_RAM_MB;
        String ramRaw = props.getProperty("ram");
        if (ramRaw != null) {
            try {
                ram = Integer.parseInt(ramRaw.trim());
            } catch (NumberFormatException ignored) {
                // оставляем значение по умолчанию
            }
        }
        String nick = props.getProperty("nickname", "Player");
        return new AppSettings(Paths.get(folder), ip, port, ram, nick);
    }
}

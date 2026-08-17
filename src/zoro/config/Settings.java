package zoro.config;

import java.io.*;
import java.nio.file.Path;
import java.nio.file.Paths;

import java.util.Properties;

public class Settings {
    private static Path PATH_TO_MINECRAFT_FOLDER;
    private static File CONFIG;
    private static int PORT;
    private static int RAM;
    private static String SERVER_IP;
    private static String NICKNAME;
    private static final String LAUNCHER_VERSION = "2.2(neo)";

    public static void init() throws IOException, ClassNotFoundException {
        Path userFolder = Paths.get(System.getProperty("user.home"));
        CONFIG = new File(userFolder + "/documents/ZoroInc/config.txt");
        if (!CONFIG.exists()) {
            CONFIG.getParentFile().mkdirs();
            CONFIG.createNewFile();
            saveDefaults();
        }
        loadSettings();
    }

    public static void saveDefaults() throws IOException {
        Properties props = new Properties();
        String pathToMinecraftFolder = Paths.get(System.getProperty(
                "user.home"), "AppData", "Roaming", ".minecraft").toString();
        props.setProperty("minecraft_folder", pathToMinecraftFolder);
        props.setProperty("server_ip", "TheCultOfAnger.minerent.io");
        props.setProperty("port", "31987");
        props.setProperty("current_version", "1.0.0");
        props.setProperty("ram", "6144");

        try (FileWriter writer = new FileWriter(CONFIG)) {
            props.store(writer, "Configuration application");
        }
    }

    public static void loadSettings() throws IOException, ClassNotFoundException {
        Properties props = new Properties();
        try (FileReader reader = new FileReader(CONFIG)) {
            props.load(reader);
        }

        checkValidation(props);
        PATH_TO_MINECRAFT_FOLDER = Paths.get(props.getProperty("minecraft_folder"));
        SERVER_IP = props.getProperty("server_ip");
        RAM = Integer.parseInt(props.getProperty("ram"));
        PORT = Integer.parseInt(props.getProperty("port"));
        NICKNAME = props.getProperty("nickname");
    }

    public static void saveSettings() throws IOException {
        Properties props = new Properties();
        props.setProperty("minecraft_folder", PATH_TO_MINECRAFT_FOLDER.toString());
        props.setProperty("server_ip", SERVER_IP);
        props.setProperty("ram", String.valueOf(RAM));
        props.setProperty("port", String.valueOf(PORT));

        if (NICKNAME != null) {
            props.setProperty("nickname", NICKNAME);
        }

        checkValidation(props);

        FileWriter writer = new FileWriter(CONFIG);
        props.store(writer, "Configuration application");
    }

    private static void checkValidation(Properties props) throws IOException {
        String mcFolder = props.getProperty("minecraft_folder");
        String ip = props.getProperty("server_ip");
        String portStr = props.getProperty("port");

        if (mcFolder == null || ip == null || portStr == null) {
            throw new IllegalArgumentException("Некоторые параметры отсутствуют в config.txt");
        }

        int port;
        try {
            port = Integer.parseInt(portStr);
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("port вне диапазона 1-65535: " + port);
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("port не является числом: " + portStr);
        }
    }

    public static Path getPathToMinecraftFolder() {
        return PATH_TO_MINECRAFT_FOLDER;
    }

    public static int getPort() {
        return PORT;
    }

    public static String getServerIP() {
        return SERVER_IP;
    }

    public static String getNick () {
        return NICKNAME;
    }

    public static void setPathToMinecraftFolder(Path pathToMinecraftFolder) {
        PATH_TO_MINECRAFT_FOLDER = pathToMinecraftFolder;
    }

    public static void setPort(int port) {
        PORT = port;
    }

    public static void setNick(String nick){
        NICKNAME = nick;
    }

    public static void setServerIP(String serverIP) {
        SERVER_IP = serverIP;
    }

    public static void setRAM(int RAM) {
        Settings.RAM = RAM;
    }

    public static int getRAM() {
        return RAM;
    }

    public static String getLauncherVersion() {
        return LAUNCHER_VERSION;
    }
}


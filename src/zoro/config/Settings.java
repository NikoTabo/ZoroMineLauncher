package zoro.config;

import zoro.ModExceptionList;

import java.io.*;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Properties;

public class Settings {
    private static Path PATH_TO_MINECRAFT_FOLDER;
    private static File CONFIG;
    private static int PORT;
    private static String SERVER_IP;
    private static String CURRENT_VERSION;
    private static ModExceptionList MOD_EXCEPTION_LIST;

    public static void init() throws IOException, ClassNotFoundException {
        Path userFolder = Paths.get(System.getProperty("user.home"));
        CONFIG = new File(userFolder + "/documents/ZoroInc/config.txt");
        if (!CONFIG.exists()) {
            CONFIG.getParentFile().mkdirs();
            CONFIG.createNewFile();
            saveDefaults();
        }
        if (!new File(userFolder + "/documents/ZoroInc/exceptions.txt").exists()){
            MOD_EXCEPTION_LIST = new ModExceptionList();
            serializeExceptionsList();
        }
        loadSettings();
    }

    public static void saveDefaults() throws IOException {
        Properties props = new Properties();
        String pathToMinecraftFolder = Paths.get(System.getProperty(
                "user.home"), "AppData", "Roaming", ".minecraft").toString();
        props.setProperty("minecraft_folder", pathToMinecraftFolder);
        props.setProperty("server_ip", "TheCultOfAnger.minerent.io");
        props.setProperty("port", "25923");
        props.setProperty("current_version", "1.0.0");

        serializeExceptionsList();

        try (FileWriter writer = new FileWriter(CONFIG)) {
            props.store(writer, "Configuration application");
        }
    }

    public static void loadSettings() throws IOException, ClassNotFoundException {
        Properties props = new Properties();
        try (FileReader reader = new FileReader(CONFIG)) {
            props.load(reader);
        }

        deserializeExceptionsList();

        checkValidation(props);
        CURRENT_VERSION = props.getProperty("current_version");
        PATH_TO_MINECRAFT_FOLDER = Paths.get(props.getProperty("minecraft_folder"));
        SERVER_IP = props.getProperty("server_ip");
        PORT = Integer.parseInt(props.getProperty("port"));
    }

    public static void saveSettings() throws IOException {
        Properties props = new Properties();
        props.setProperty("minecraft_folder", PATH_TO_MINECRAFT_FOLDER.toString());
        props.setProperty("server_ip", SERVER_IP);
        props.setProperty("port", String.valueOf(PORT));
        props.setProperty("current_version", String.valueOf(CURRENT_VERSION));

        checkValidation(props);

        serializeExceptionsList();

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

    public static void serializeExceptionsList() throws IOException {
        Path userFolder = Paths.get(System.getProperty("user.home"));
        FileOutputStream outputStream = new FileOutputStream(userFolder + "/documents/ZoroInc/exceptions.txt");
        ObjectOutputStream objectOutputStream = new ObjectOutputStream(outputStream);

        objectOutputStream.writeObject(MOD_EXCEPTION_LIST);
    }

    public static void deserializeExceptionsList() throws IOException, ClassNotFoundException {
        Path userFolder = Paths.get(System.getProperty("user.home"));
        FileInputStream inputStream = new FileInputStream(userFolder + "/documents/ZoroInc/exceptions.txt");
        ObjectInputStream objectInputStream = new ObjectInputStream(inputStream);
        MOD_EXCEPTION_LIST = (ModExceptionList) objectInputStream.readObject();
        int a = 0;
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

    public static String getCurrentVersion() {
        return CURRENT_VERSION;
    }

    public static ArrayList<String> getModExceptionList() throws IOException {
        if (MOD_EXCEPTION_LIST == null) {
            MOD_EXCEPTION_LIST = new ModExceptionList();
            serializeExceptionsList();
        }
        return new ArrayList<>(MOD_EXCEPTION_LIST.getExceptions());
    }

    public static void setModExceptionList(ArrayList<String> allExceptions) {
        MOD_EXCEPTION_LIST.setExceptions(allExceptions);
    }

    public static void setCurrentVersion(String currentVersion) {
        CURRENT_VERSION = currentVersion;
    }

    public static void setPathToMinecraftFolder(Path pathToMinecraftFolder) {
        PATH_TO_MINECRAFT_FOLDER = pathToMinecraftFolder;
    }

    public static void setPort(int port) {
        PORT = port;
    }

    public static void setServerIP(String serverIP) {
        SERVER_IP = serverIP;
    }
}


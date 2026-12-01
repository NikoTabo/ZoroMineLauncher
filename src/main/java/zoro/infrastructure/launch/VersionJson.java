package zoro.infrastructure.launch;

import java.util.List;
import java.util.Map;

/**
 * Модель version-JSON Minecraft/Forge/NeoForge (deserialized Gson-ом). Поля, которые нам нужны.
 */
public class VersionJson {
    public String id;
    public String inheritsFrom;
    public String mainClass;
    public String assets;
    public AssetIndex assetIndex;
    public String minecraftArguments; // legacy (до 1.13)
    public Arguments arguments;
    public List<Library> libraries;
    public JavaVersion javaVersion;

    public static class Arguments {
        public List<Object> jvm;
        public List<Object> game;
    }

    public static class AssetIndex {
        public String id;
    }

    public static class JavaVersion {
        public Integer majorVersion;
    }

    public static class Library {
        public String name;
        public Downloads downloads;
        public List<Rule> rules;
        public Map<String, String> natives;
    }

    public static class Downloads {
        public Artifact artifact;
    }

    public static class Artifact {
        public String path;
        public String url;
        public String sha1;
        public long size;
    }

    public static class Rule {
        public String action;
        public Os os;
        public Object features;

        public static class Os {
            public String name;
            public String version;
            public String arch;
        }
    }
}

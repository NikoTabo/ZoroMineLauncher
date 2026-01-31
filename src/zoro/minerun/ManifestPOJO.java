package zoro.minerun;

import com.google.gson.JsonElement;
import java.util.List;

public class ManifestPOJO {
    public String id;
    public String inheritsFrom;
    public String mainClass;
    public String type;
    public String assets;
    public Arguments arguments;
    public List<Library> libraries;

    public static class Arguments {
        public List<JsonElement> game;
        public List<JsonElement> jvm;
    }

    public static class Library {
        public String name;
        public Downloads downloads;
        public List<Rule> rules;

        public static class Downloads {
            public Artifact artifact;
        }

        public static class Artifact {
            public String path;
            public String sha1;
            public int size;
            public String url;
        }
    }

    public static class Rule {
        public String action; // "allow" или "disallow"
        public OS os;
        public Object features;

        public static class OS {
            public String name; // "windows", "osx", "linux"
        }
    }
}
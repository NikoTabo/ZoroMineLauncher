package zoro.minerun;
import java.util.*;

public class ManifestPOJO {
    public String mainClass;
    public String assets;
    public List<Library> libraries;
    public Arguments arguments;

    public static class Library {
        public String name;
        public Downloads downloads;
        public List<Rule> rules;
    }
    public static class Downloads {
        public Artifact artifact;
    }
    public static class Artifact {
        public String path;
    }
    public static class Arguments {
        public List<Object> jvm;
        public List<Object> game;
    }
    public static class Rule {
        public String action;
        public OS os;
    }
    public static class OS {
        public String name;
    }
}
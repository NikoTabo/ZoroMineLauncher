package zoro.infrastructure.launch;

import java.util.List;

/**
 * Слитая (по цепочке {@code inheritsFrom}) версия: то, из чего собираются аргументы и classpath.
 */
public class ResolvedVersion {
    public String mainClass;
    public String assetIndex;
    public List<VersionJson.Library> libraries;
    /** JVM-аргументы: сначала родительские, потом дочерние. */
    public List<Object> jvmArgs;
    /** Game-аргументы: сначала родительские, потом дочерние. */
    public List<Object> gameArgs;
    /** Legacy-строка аргументов (до 1.13), если modern {@code arguments} отсутствует. */
    public String minecraftArguments;
}

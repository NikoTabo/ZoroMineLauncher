package zoro.util;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Тонкая обёртка над {@link java.util.logging}, чтобы не разносить систему логирования по коду.
 */
public final class Log {
    private static final Logger LOGGER = Logger.getLogger("zoro");

    private Log() {
    }

    public static void info(String message) {
        LOGGER.info(message);
    }

    public static void warn(String message) {
        LOGGER.warning(message);
    }

    public static void error(String message, Throwable error) {
        LOGGER.log(Level.SEVERE, message, error);
    }

    public static void error(String message) {
        LOGGER.log(Level.SEVERE, message);
    }
}

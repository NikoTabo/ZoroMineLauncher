package zoro.domain;

/**
 * Общее исключение предметной области/приложения с сообщением для пользователя.
 */
public class LauncherException extends RuntimeException {
    public LauncherException(String message) {
        super(message);
    }

    public LauncherException(String message, Throwable cause) {
        super(message, cause);
    }
}

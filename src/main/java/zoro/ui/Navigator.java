package zoro.ui;

/**
 * Навигация между окнами и запуск фоновых операций (реализуется точкой входа {@code ui.App}).
 */
public interface Navigator {
    void openMain();

    void openSettings();

    void openMods();

    /** Переподключиться к серверу и обновить отображаемую версию сборки. */
    void refreshConnection();

    /**
     * Переподключиться к серверу. При {@code userInitiated} о неудаче сообщается диалогом —
     * при автоматических попытках подсказка остаётся в окне.
     */
    void refreshConnection(boolean userInitiated);

    /** Запустить синхронизацию; при {@code launchAfter} — по завершении запустить игру. */
    void startSync(boolean launchAfter);

    /** Отменить текущую синхронизацию. */
    void cancelCurrent();
}

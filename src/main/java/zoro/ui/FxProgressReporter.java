package zoro.ui;

import javafx.application.Platform;
import zoro.application.ProgressReporter;
import zoro.application.SyncPhase;

/**
 * Передаёт прогресс из рабочих потоков в JavaFX-свойства {@link AppContext}.
 */
public class FxProgressReporter implements ProgressReporter {
    private final AppContext context;

    public FxProgressReporter(AppContext context) {
        this.context = context;
    }

    @Override
    public void phase(SyncPhase phase) {
        Platform.runLater(() -> context.setPhase(phase));
    }

    @Override
    public void progress(double value) {
        Platform.runLater(() -> context.setProgress(value));
    }
}

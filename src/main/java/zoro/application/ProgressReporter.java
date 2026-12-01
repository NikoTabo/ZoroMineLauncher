package zoro.application;

/**
 * Приёмник прогресса от сервисов (без привязки к JavaFX).
 */
public interface ProgressReporter {
    void phase(SyncPhase phase);

    /** value в диапазоне 0..1. */
    void progress(double value);

    static ProgressReporter noop() {
        return new ProgressReporter() {
            @Override
            public void phase(SyncPhase phase) {
            }

            @Override
            public void progress(double value) {
            }
        };
    }
}

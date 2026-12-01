package zoro.application;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Токен отмены длительной операции.
 */
public class CancellationToken {
    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    public void cancel() {
        cancelled.set(true);
    }

    public boolean isCancelled() {
        return cancelled.get();
    }
}

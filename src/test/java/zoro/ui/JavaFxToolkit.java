package zoro.ui;

import javafx.application.Platform;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Поднимает JavaFX один раз на весь тестовый JVM: {@code Platform.startup} можно вызвать только
 * единожды, поэтому второй тест с собственным запуском падал бы с {@code IllegalStateException}.
 */
final class JavaFxToolkit {
    private static final long TIMEOUT_SECONDS = 30;

    private static boolean started;

    private JavaFxToolkit() {
    }

    static synchronized void ensureStarted() throws InterruptedException {
        if (started) {
            return;
        }
        CountDownLatch ready = new CountDownLatch(1);
        try {
            Platform.startup(ready::countDown);
        } catch (IllegalStateException alreadyStarted) {
            // JavaFX поднял другой тест в этом же JVM — это не ошибка.
            started = true;
            return;
        }
        if (!ready.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            throw new IllegalStateException("JavaFX не запустился за " + TIMEOUT_SECONDS + " с");
        }
        started = true;
    }
}

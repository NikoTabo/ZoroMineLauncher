package zoro.ui;

import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import zoro.config.AppSettings;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Загружает все FXML-окна приложения: ловит опечатки в {@code fx:controller}, {@code fx:id}
 * и обработчиках, которые иначе всплыли бы только при открытии окна.
 */
class FxmlLoadingTest {
    private static final List<String> WINDOWS = List.of(
            "/fxml/MainWindow.fxml",
            "/fxml/SettingsWindow.fxml",
            "/fxml/ProgressDialog.fxml",
            "/fxml/ModsWindow.fxml");

    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        JavaFxToolkit.ensureStarted();
    }

    @Test
    void allWindowsLoadWithControllers() throws Exception {
        AppContext context = new AppContext(new InMemorySettingsStore());

        for (String resource : WINDOWS) {
            AtomicReference<Throwable> failure = new AtomicReference<>();
            AtomicReference<Fxml.LoadResult<?>> result = new AtomicReference<>();
            CountDownLatch done = new CountDownLatch(1);

            Platform.runLater(() -> {
                try {
                    result.set(Fxml.load(resource, context));
                } catch (Throwable error) {
                    failure.set(error);
                } finally {
                    done.countDown();
                }
            });

            assertTrue(done.await(30, TimeUnit.SECONDS), "таймаут загрузки " + resource);
            assertNull(failure.get(), () -> resource + " не загрузился: " + failure.get());
            assertNotNull(result.get().root(), resource);
            assertNotNull(result.get().controller(), resource);
        }
    }

    /** Настройки в памяти: тест не должен трогать config.txt пользователя. */
    private static final class InMemorySettingsStore
            implements zoro.application.ports.SettingsStore {
        private AppSettings settings = AppSettings.defaults();

        @Override
        public AppSettings load() {
            return settings;
        }

        @Override
        public void save(AppSettings value) {
            this.settings = value;
        }
    }
}

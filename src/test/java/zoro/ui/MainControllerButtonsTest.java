package zoro.ui;

import javafx.application.Platform;
import javafx.scene.control.Button;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import zoro.application.ports.SettingsStore;
import zoro.config.AppSettings;

import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Доступность кнопок главного окна: без связи и во время операций они заблокированы, а работающая
 * игра кнопки не блокирует — второй клиент запускать разрешено.
 */
class MainControllerButtonsTest {
    private static final long TIMEOUT_SECONDS = 30;

    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        JavaFxToolkit.ensureStarted();
    }

    @Test
    void buttonsFollowConnectionAndOperationsIgnoringRunningGame() throws Exception {
        onFxThread(() -> {
            AppContext context = new AppContext(new InMemorySettingsStore());
            Fxml.LoadResult<MainController> loaded = Fxml.load("/fxml/MainWindow.fxml", context);
            MainController controller = loaded.controller();
            Button start = button(controller, "button_start");
            Button downloadOnly = button(controller, "button_only_download");
            Button repair = button(controller, "button_repair");

            assertTrue(start.isDisabled(), "без связи запуск недоступен");
            assertTrue(downloadOnly.isDisabled(), "без связи скачивание недоступно");
            assertTrue(repair.isDisabled(), "без связи починка недоступна");

            context.connectedProperty().set(true);
            assertFalse(start.isDisabled());
            assertFalse(downloadOnly.isDisabled());
            assertFalse(repair.isDisabled());

            context.setSyncing(true);
            assertTrue(start.isDisabled(), "во время синхронизации кнопки заблокированы");
            assertTrue(downloadOnly.isDisabled(), "во время синхронизации кнопки заблокированы");
            context.setSyncing(false);

            context.setLaunching(true);
            assertTrue(start.isDisabled(), "на время запуска кнопки заблокированы");
            assertEquals("Запускается…", start.getText());
            context.setLaunching(false);
            assertEquals("Играть", start.getText());

            context.setGameRunning(true);
            assertFalse(start.isDisabled(), "работающая игра не блокирует запуск второго клиента");
            assertFalse(repair.isDisabled(), "работающая игра не блокирует починку");
        });
    }

    /** Поле контроллера заполняется через FXML-инъекцию, поэтому в тесте достаём его рефлексией. */
    private static Button button(MainController controller, String field) throws Exception {
        Field declared = MainController.class.getDeclaredField(field);
        declared.setAccessible(true);
        return (Button) declared.get(controller);
    }

    private static void onFxThread(FxRunnable action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable error) {
                failure.set(error);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "таймаут выполнения на потоке JavaFX");
        Throwable error = failure.get();
        if (error instanceof Exception exception) {
            throw exception;
        }
        if (error != null) {
            throw new AssertionError(error);
        }
    }

    private interface FxRunnable {
        void run() throws Exception;
    }

    /** Настройки в памяти: тест не должен трогать config.txt пользователя. */
    private static final class InMemorySettingsStore implements SettingsStore {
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

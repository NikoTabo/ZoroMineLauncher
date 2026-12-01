package zoro.ui;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import zoro.application.CancellationToken;
import zoro.application.SyncPhase;
import zoro.application.service.LaunchRequest;
import zoro.application.service.SyncService;
import zoro.config.AppSettings;
import zoro.domain.model.Manifest;
import zoro.domain.model.SyncPlan;
import zoro.domain.policy.Compatibility;
import zoro.infrastructure.fs.PropertiesSettingsStore;
import zoro.ui.dialogs.Dialogs;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Точка входа JavaFX и composition root: собирает граф зависимостей и реализует {@link Navigator}.
 */
public class App extends Application implements Navigator {
    /** Сколько ждать процесс игры, прежде чем считать запуск успешным. */
    private static final long STARTUP_GRACE_SECONDS = 3;
    /**
     * Сколько держать кнопки запуска заблокированными после старта процесса. Обратной связи от
     * запуска Java-процесса нет, поэтому окно ожидания защищает от нескольких клиентов подряд.
     */
    private static final int LAUNCH_BLOCK_SECONDS = 20;
    /** Сколько ждать появления окна прогресса, прежде чем продолжать без него. */
    private static final long PROGRESS_SHOW_TIMEOUT_SECONDS = 5;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "zoro-worker");
        thread.setDaemon(true);
        return thread;
    });

    private AppContext context;
    private Stage primaryStage;
    private Stage progressStage;
    /** Номер запуска: таймер снимает блокировку только у своего запуска, а не у более позднего. */
    private final AtomicLong launchSequence = new AtomicLong();
    /** Сколько клиентов работает прямо сейчас — второй клиент запускать разрешено. */
    private final AtomicInteger runningClients = new AtomicInteger();

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        this.context = new AppContext(new PropertiesSettingsStore());
        this.context.setNavigator(this);

        stage.setTitle("Zoro Mod Downloader");
        openMain();
        stage.show();

        refreshConnection();
    }

    @Override
    public void stop() {
        worker.shutdownNow();
        if (context != null) {
            context.close();
        }
    }

    @Override
    public void openMain() {
        swapScene("/fxml/MainWindow.fxml");
    }

    @Override
    public void openSettings() {
        swapScene("/fxml/SettingsWindow.fxml");
    }

    @Override
    public void openMods() {
        Manifest server = context.serverManifest();
        if (server == null) {
            Dialogs.error("Нет соединения с сервером.");
            return;
        }
        try {
            Fxml.LoadResult<ModsController> loaded = Fxml.load("/fxml/ModsWindow.fxml", context);
            ModsController controller = loaded.controller();
            Stage stage = new Stage();
            stage.setTitle("Моды");
            stage.setScene(new Scene(loaded.root()));
            stage.initOwner(primaryStage);
            stage.initModality(Modality.WINDOW_MODAL);
            stage.setMinWidth(700);
            stage.setMinHeight(420);
            controller.bind(server);
            stage.setOnHidden(event -> controller.shutdown());
            stage.show();
        } catch (IOException e) {
            Dialogs.error("Не удалось открыть окно «Моды». " + e.getMessage());
        }
    }

    @Override
    public void refreshConnection() {
        refreshConnection(false);
    }

    @Override
    public void refreshConnection(boolean userInitiated) {
        context.setConnecting(true);
        worker.submit(() -> {
            String failure = null;
            try {
                context.reconnect();
            } catch (Exception e) {
                failure = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            String reason = failure;
            Platform.runLater(() -> {
                context.setConnecting(false);
                if (reason == null) {
                    context.connectedProperty().set(true);
                } else {
                    context.setServerManifest(null);
                    context.connectedProperty().set(false);
                    if (userInitiated) {
                        Dialogs.error("Не удалось подключиться к серверу.\n" + reason);
                    }
                }
            });
        });
    }

    @Override
    public void startSync(boolean launchAfterSync) {
        if (context.syncingProperty().get()) {
            return;
        }
        // Блокируем кнопки сразу и на потоке интерфейса: синхронизация бывает долгой, а второе
        // нажатие запустило бы её параллельно на том же соединении.
        context.setSyncing(true);
        worker.submit(() -> {
            boolean launchNeeded = false;
            try {
                launchNeeded = applyUpdates(launchAfterSync);
            } catch (Exception e) {
                context.setPhase(SyncPhase.FAILED);
                String message = e.getMessage() == null ? e.toString() : e.getMessage();
                Platform.runLater(() -> Dialogs.error(message));
            }
            if (launchNeeded) {
                launchGame();
            }
            Platform.runLater(() -> context.setSyncing(false));
        });
    }

    /**
     * Проверяет сборку и, если есть что обновлять, показывает прогресс и применяет изменения.
     * Окно прогресса появляется только когда действительно есть работа — актуальная сборка
     * запускается без лишних диалогов.
     *
     * @return {@code true}, если после подготовки нужно запускать игру
     */
    private boolean applyUpdates(boolean launchAfterSync) throws IOException {
        SyncService sync = context.syncService();
        Manifest server = sync.fetchServerManifest();
        Compatibility.requireCompatible(server, AppSettings.LAUNCHER_VERSION);
        context.setServerManifest(server);
        context.connectedProperty().set(true);

        CancellationToken token = context.startCancellable();
        SyncPlan plan = sync.plan(server);
        if (plan.isEmpty()) {
            context.setPhase(SyncPhase.FINISHED);
            if (launchAfterSync) {
                return true;
            }
            Platform.runLater(() -> Dialogs.info("Актуальная версия", "Сборка уже установлена."));
            return false;
        }

        showProgressAndWait();
        boolean applied;
        try {
            sync.apply(server, plan, new FxProgressReporter(context), token);
            applied = !token.isCancelled();
        } finally {
            Platform.runLater(this::closeProgress);
        }
        return applied && launchAfterSync;
    }

    @Override
    public void cancelCurrent() {
        context.cancel();
    }

    /**
     * Запускает игру. Второй клиент разрешён: кнопки блокируются не на всё время работы игры,
     * а только на окно запуска — его и снимает {@link #scheduleLaunchUnblock(long)}.
     */
    private void launchGame() {
        Manifest manifest = context.serverManifest();
        if (manifest == null) {
            return;
        }
        long sequence = launchSequence.incrementAndGet();
        try {
            LaunchRequest request = new LaunchRequest(manifest, context.settings().minecraftFolder(),
                    context.settings().nickname(), context.settings().ramMb(),
                    context.settings().serverIp());
            Process process = context.launchService().launch(request);
            Platform.runLater(() -> context.setLaunching(true));
            scheduleLaunchUnblock(sequence);
            watchGameProcess(process);
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            Platform.runLater(() -> Dialogs.error("Ошибка запуска: " + message));
        }
    }

    /**
     * Снимает блокировку кнопок запуска через окно ожидания. Своё окно снимает только свой запуск:
     * если пользователь успел запустить второй клиент, более ранний таймер ничего не сделает.
     */
    private void scheduleLaunchUnblock(long sequence) {
        Thread timer = new Thread(() -> {
            try {
                Thread.sleep(TimeUnit.SECONDS.toMillis(LAUNCH_BLOCK_SECONDS));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            if (launchSequence.get() == sequence) {
                Platform.runLater(() -> context.setLaunching(false));
            }
        }, "zoro-launch-unblock");
        timer.setDaemon(true);
        timer.start();
    }

    /**
     * Даёт процессу время подняться: мгновенный выход означает, что игра упала, и об этом нужно
     * сказать. Работающая игра кнопки не блокирует — второй клиент запускать разрешено.
     */
    private void watchGameProcess(Process process) {
        try {
            if (process.waitFor(STARTUP_GRACE_SECONDS, TimeUnit.SECONDS)) {
                Platform.runLater(() -> context.setLaunching(false));
                Path log = context.settings().minecraftFolder().resolve("logs").resolve("latest.log");
                Platform.runLater(() -> Dialogs.error("Игра завершилась сразу после запуска."
                        + " Подробности в журнале игры: " + log));
                return;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }

        runningClients.incrementAndGet();
        Platform.runLater(() -> context.setGameRunning(true));
        Thread watcher = new Thread(() -> {
            try {
                process.waitFor();
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } finally {
                int stillRunning = runningClients.decrementAndGet();
                Platform.runLater(() -> context.setGameRunning(stillRunning > 0));
            }
        }, "zoro-game-watch");
        watcher.setDaemon(true);
        watcher.start();
    }

    /** Показывает окно прогресса и дожидается, пока оно реально появится на экране. */
    private void showProgressAndWait() {
        context.setProgress(0);
        context.setPhase(SyncPhase.IDLE);
        if (Platform.isFxApplicationThread()) {
            showProgress();
            return;
        }
        CountDownLatch shown = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                showProgress();
            } finally {
                shown.countDown();
            }
        });
        try {
            shown.await(PROGRESS_SHOW_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void swapScene(String resource) {
        try {
            Fxml.LoadResult<Object> loaded = Fxml.load(resource, context);
            if (primaryStage.getScene() == null) {
                primaryStage.setScene(new Scene(loaded.root()));
            } else {
                primaryStage.getScene().setRoot(loaded.root());
            }
        } catch (IOException | LinkageError e) {
            // LinkageError ловим наравне с IOException: если в готовой сборке не хватает
            // модуля JDK, класс контроллера не загружается и окно молча не открывается.
            Dialogs.error("Не удалось открыть окно. " + e);
        }
    }

    private void showProgress() {
        if (progressStage == null) {
            try {
                Fxml.LoadResult<ProgressDialogController> loaded =
                        Fxml.load("/fxml/ProgressDialog.fxml", context);
                Stage stage = new Stage();
                stage.setTitle("Прогресс выполнения");
                stage.setScene(new Scene(loaded.root()));
                stage.setResizable(false);
                stage.initModality(Modality.APPLICATION_MODAL);
                stage.initOwner(primaryStage);
                stage.setOnCloseRequest(event -> {
                    event.consume();
                    cancelCurrent();
                });

                Rectangle2D bounds = Screen.getPrimary().getBounds();
                stage.setWidth(bounds.getWidth() * 0.3);
                stage.setHeight(bounds.getHeight() * 0.3);
                stage.setX((bounds.getWidth() - stage.getWidth()) / 2);
                stage.setY((bounds.getHeight() - stage.getHeight()) / 2);
                progressStage = stage;
            } catch (IOException e) {
                Dialogs.error("Не удалось открыть окно прогресса. " + e.getMessage());
                return;
            }
        }
        progressStage.show();
    }

    private void closeProgress() {
        if (progressStage != null) {
            progressStage.hide();
        }
    }
}

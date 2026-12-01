package zoro.ui;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import zoro.application.CancellationToken;
import zoro.application.SyncPhase;
import zoro.application.ports.SettingsStore;
import zoro.application.service.LaunchService;
import zoro.application.service.ModCatalogService;
import zoro.application.service.SyncService;
import zoro.config.AppSettings;
import zoro.domain.model.Manifest;
import zoro.infrastructure.fs.JsonStateStore;
import zoro.infrastructure.net.UpdateClient;

import java.io.IOException;

/**
 * Разделяемое состояние приложения: настройки, соединение с сервером, сервисы и свойства прогресса.
 */
public class AppContext {
    private final SettingsStore settingsStore;
    private AppSettings settings;

    private final ObjectProperty<SyncPhase> phase = new SimpleObjectProperty<>(SyncPhase.IDLE);
    private final DoubleProperty progress = new SimpleDoubleProperty(0);
    private final BooleanProperty connected = new SimpleBooleanProperty(false);
    private final BooleanProperty connecting = new SimpleBooleanProperty(false);
    private final BooleanProperty launching = new SimpleBooleanProperty(false);
    private final BooleanProperty syncing = new SimpleBooleanProperty(false);
    private final BooleanProperty gameRunning = new SimpleBooleanProperty(false);

    private UpdateClient client;
    private String clientHost;
    private int clientPort;
    private Manifest serverManifest;
    private CancellationToken token;
    private Navigator navigator;

    public AppContext(SettingsStore settingsStore) {
        this.settingsStore = settingsStore;
        this.settings = settingsStore.load();
    }

    /** Навигация и фоновые задачи; устанавливается точкой входа {@code ui.App}. */
    public Navigator navigator() {
        return navigator;
    }

    public void setNavigator(Navigator navigator) {
        this.navigator = navigator;
    }

    public AppSettings settings() {
        return settings;
    }

    public void updateSettings(AppSettings value) {
        boolean serverChanged = !value.serverIp().equals(settings.serverIp())
                || value.port() != settings.port();
        this.settings = value;
        settingsStore.save(value);
        if (serverChanged) {
            if (client != null) {
                client.close();
                client = null;
            }
            serverManifest = null;
            connected.set(false);
        }
    }

    public UpdateClient client() {
        if (client == null
                || !settings.serverIp().equals(clientHost)
                || settings.port() != clientPort) {
            if (client != null) {
                client.close();
            }
            client = new UpdateClient(settings.serverIp(), settings.port());
            clientHost = settings.serverIp();
            clientPort = settings.port();
        }
        return client;
    }

    /** Подключается и загружает серверный манифест. */
    public void connect() throws IOException {
        Manifest manifest = client().fetchManifest();
        if (manifest == null) {
            throw new IOException("Сервер не передал манифест сборки");
        }
        serverManifest = manifest;
    }

    /**
     * Принудительное переподключение: сбрасывает закэшированное соединение, чтобы обновление
     * действительно проверяло связь с сервером, а не переиспользовало старый сокет.
     */
    public void reconnect() throws IOException {
        if (client != null) {
            client.close();
        }
        serverManifest = null;
        connect();
    }

    public Manifest serverManifest() {
        return serverManifest;
    }

    public void setServerManifest(Manifest value) {
        this.serverManifest = value;
    }

    public String currentPackVersion() {
        return new JsonStateStore(settings.minecraftFolder()).load().appliedPackVersion;
    }

    public SyncService syncService() {
        return new SyncService(client(), new JsonStateStore(settings.minecraftFolder()),
                settings.minecraftFolder());
    }

    public ModCatalogService modCatalogService() {
        return new ModCatalogService(new JsonStateStore(settings.minecraftFolder()),
                settings.minecraftFolder());
    }

    public LaunchService launchService() {
        return new LaunchService();
    }

    public ObjectProperty<SyncPhase> phaseProperty() {
        return phase;
    }

    public DoubleProperty progressProperty() {
        return progress;
    }

    public BooleanProperty connectedProperty() {
        return connected;
    }

    /** Идёт попытка подключения: UI показывает «Подключение…» и блокирует повторное нажатие. */
    public BooleanProperty connectingProperty() {
        return connecting;
    }

    public void setConnecting(boolean value) {
        connecting.set(value);
    }

    /**
     * Запуск игры в процессе: кнопки запуска заблокированы, чтобы из-за отсутствия обратной связи
     * от процесса не подняли несколько клиентов подряд. Снимается по таймеру, а не по выходу из игры.
     */
    public BooleanProperty launchingProperty() {
        return launching;
    }

    public void setLaunching(boolean value) {
        launching.set(value);
    }

    /** Идёт синхронизация сборки: сетевые кнопки заблокированы, чтобы не запустить две подряд. */
    public BooleanProperty syncingProperty() {
        return syncing;
    }

    public void setSyncing(boolean value) {
        syncing.set(value);
    }

    /** Игра запущена и работает; сбрасывается, когда завершился последний клиент. */
    public BooleanProperty gameRunningProperty() {
        return gameRunning;
    }

    public void setGameRunning(boolean value) {
        gameRunning.set(value);
    }

    public void setPhase(SyncPhase value) {
        phase.set(value);
    }

    public void setProgress(double value) {
        progress.set(value);
    }

    public CancellationToken startCancellable() {
        token = new CancellationToken();
        return token;
    }

    public void cancel() {
        if (token != null) {
            token.cancel();
        }
    }

    public CancellationToken token() {
        return token;
    }

    public void close() {
        if (client != null) {
            client.close();
        }
    }
}

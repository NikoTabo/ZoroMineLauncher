package zoro.ui;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import zoro.application.SyncPhase;
import zoro.config.AppSettings;
import zoro.domain.model.Manifest;
import zoro.ui.dialogs.Dialogs;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Главное окно: версии сборки, ник, запуск игры и запуск синхронизации.
 */
public class MainController implements ContextAware {
    @FXML
    private Label local_version_build;
    @FXML
    private Label global_version_build;
    @FXML
    private Button button_start;
    @FXML
    private Button button_only_download;
    @FXML
    private Button button_refresh;
    @FXML
    private Button button_repair;
    @FXML
    private Label label_version;
    @FXML
    private TextField field_nick;

    private AppContext context;

    @Override
    public void setContext(AppContext context) {
        this.context = context;
        field_nick.setText(context.settings().nickname());
        label_version.setText("Ver " + AppSettings.LAUNCHER_VERSION);

        button_start.disableProperty().bind(busyProperty());
        button_only_download.disableProperty().bind(busyProperty());
        button_repair.disableProperty().bind(busyProperty());
        button_refresh.disableProperty().bind(context.connectingProperty());
        // Обратной связи от запуска Java-процесса нет, поэтому кнопка сама показывает, что клиент
        // поднимается: иначе кажется, что нажатие не сработало, и жмут ещё раз.
        button_start.textProperty().bind(Bindings.when(context.launchingProperty())
                .then("Запускается…")
                .otherwise("Играть"));
        context.connectedProperty().addListener((obs, old, connected) -> refreshLabels());
        context.connectingProperty().addListener((obs, old, connecting) -> refreshLabels());
        context.phaseProperty().addListener((obs, old, phase) -> {
            if (phase == SyncPhase.FINISHED) {
                refreshLabels();
            }
        });
        refreshLabels();
    }

    @FXML
    public void handlerdButtonOnlyDownload() {
        requireConnection(() -> context.navigator().startSync(false));
    }

    @FXML
    public void handlerButtonStart() {
        if (!validateNickname()) {
            return;
        }
        requireConnection(() -> context.navigator().startSync(true));
    }

    @FXML
    public void handlerButtonSaveNick() {
        String nickname = field_nick.getText() == null ? "" : field_nick.getText().trim();
        if (nickname.isEmpty()) {
            Dialogs.error("Ник не может быть пустым.");
            return;
        }
        context.updateSettings(context.settings().withNickname(nickname));
        Dialogs.info("Сохранено", "Ник сохранён: " + nickname);
    }

    @FXML
    public void handlerButtonSettings() {
        context.navigator().openSettings();
    }

    @FXML
    public void handlerButtonMods() {
        context.navigator().openMods();
    }

    @FXML
    public void handlerButtonRefresh() {
        context.navigator().refreshConnection(true);
    }

    /** «Починить игру»: полная перепроверка файлов сборки и докачка недостающих. */
    @FXML
    public void handlerButtonRepair() {
        requireConnection(() -> context.navigator().startSync(false));
    }

    @FXML
    public void handlerButtonOpenFolder() {
        Path folder = context.settings().minecraftFolder();
        try {
            File directory = folder.toFile();
            if (!directory.exists()) {
                Files.createDirectories(folder);
            }
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(directory);
            } else {
                Dialogs.error("Ваша операционная система не поддерживает автоматическое открытие папок.");
            }
        } catch (IOException e) {
            Dialogs.error("Не удалось открыть папку: " + e.getMessage());
        }
    }

    @FXML
    public void imageStreamerAshir() {
        openLink("https://www.twitch.tv/ashir_747");
    }

    @FXML
    public void imageStreamerWulf() {
        openLink("https://www.twitch.tv/iwolfcat");
    }

    @FXML
    public void imageStreamerAsakypa() {
        openLink("https://www.twitch.tv/asakypa");
    }

    @FXML
    public void imageStreamerZic() {
        openLink("https://www.twitch.tv/mrzic_tcoa");
    }

    @FXML
    public void imageStreamerZoro() {
        openLink("https://www.twitch.tv/zorold12");
    }

    /**
     * Кнопки синхронизации и запуска недоступны без соединения, пока идёт синхронизация и на время
     * запуска клиента. Работающая игра кнопки не блокирует: второй клиент запускать разрешено,
     * а запуск снимает блокировку сам через {@code App.LAUNCH_BLOCK_SECONDS}.
     */
    private BooleanBinding busyProperty() {
        return context.connectedProperty().not()
                .or(context.syncingProperty())
                .or(context.launchingProperty());
    }

    private void requireConnection(Runnable action) {
        if (!context.connectedProperty().get()) {
            Dialogs.error("Нет соединения с сервером. Нажмите «Переподключиться».");
            context.navigator().refreshConnection();
            return;
        }
        action.run();
    }

    private boolean validateNickname() {
        String nickname = context.settings().nickname();
        if (nickname == null || nickname.isBlank() || "Player".equals(nickname)) {
            Dialogs.error("Сначала укажите ник в поле слева и нажмите «Сохранить».");
            return false;
        }
        return true;
    }

    private void refreshLabels() {
        Platform.runLater(() -> {
            Manifest server = context.serverManifest();
            if (context.connectingProperty().get()) {
                global_version_build.setText("Подключение к серверу…");
            } else if (server == null) {
                global_version_build.setText("Нет соединения с сервером");
            } else {
                global_version_build.setText("Доступная версия сборки: " + server.packVersion);
            }
            String local = context.currentPackVersion();
            local_version_build.setText(local == null
                    ? "Ваша версия сборки: не установлена"
                    : "Ваша версия сборки: " + local);
        });
    }

    private static void openLink(String url) {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(new URI(url));
            }
        } catch (Exception ignored) {
            // ссылка недоступна — не критично
        }
    }
}

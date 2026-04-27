package zoro.controllers;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import zoro.ErrorAlert;
import zoro.client.Client;
import zoro.AppState;
import zoro.client.Manifest;
import zoro.config.Settings;
import zoro.exceptions.LauncherException;
import zoro.minerun.ArgsGenerator;
import zoro.utils.ManifestUtils;
import zoro.utils.ManifestValidator;

import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;

public class MainController {
    @FXML
    Label local_version_build;
    @FXML
    Label global_version_build;
    @FXML
    Button button_start;
    @FXML
    Button button_only_download;
    @FXML
    Label label_version;
    @FXML
    TextField field_nick;
    private static boolean canceled = false;

    @FXML
    public void handlerdButtonOnlyDownload() throws IOException {
        Manifest serverManifest = Client.getInstance().getServerManifest();
        Manifest clientManifest;
        try {
            clientManifest = ManifestUtils.getManifest(Settings.getPathToMinecraftFolder());
        } catch (IOException e) {
            clientManifest = ManifestUtils.createManifest(Settings.getPathToMinecraftFolder());
        }
        try {
            if (ManifestValidator.validationManifest(serverManifest, clientManifest)){
                new Thread(() -> {
                    try {
                        Platform.runLater(() -> AppState.setStatus(AppState.Status.READING));
                        Client.getInstance().installProcess();
                    } catch (IOException e) {
                        if (!canceled)
                            Platform.runLater(() -> new ErrorAlert("Не удалось установить соединение с сервером."));
                        if (Client.getInstance() != null) Client.getInstance().socketClose();
                    }
                }).start();

                showProgressDialog();
            }
            else showConfirmationDialog();
        } catch (LauncherException e) {
            new ErrorAlert(e.getMessage());
        } catch (IOException e) {
            new ErrorAlert("Не удалось открыть окно прогресса. " + e.getMessage());
        }
    }

    @FXML
    public void handlerButtonStart() throws Exception {
        Manifest serverManifest = Client.getInstance().getServerManifest();
        Manifest clientManifest;
        try {
            clientManifest = ManifestUtils.getManifest(Settings.getPathToMinecraftFolder());
        } catch (IOException e) {
            clientManifest = ManifestUtils.createManifest(Settings.getPathToMinecraftFolder());
        }
        try {
            if (ManifestValidator.validationManifest(serverManifest, clientManifest)){
                new Thread(() -> {
                    try {
                        Platform.runLater(() -> AppState.setStatus(AppState.Status.READING));
                        Client.getInstance().installProcess();
                    } catch (IOException e) {
                        if (!canceled)
                            Platform.runLater(() -> new ErrorAlert("Не удалось установить соединение с сервером."));
                        if (Client.getInstance() != null) Client.getInstance().socketClose();
                    }
                }).start();

                showProgressDialog();
            }
        } catch (LauncherException e) {
            new ErrorAlert(e.getMessage());
            canceled = true;
        } catch (IOException e) {
            new ErrorAlert("Не удалось открыть окно прогресса. " + e.getMessage());
            canceled = true;
        }

        // Получаем данные из UI/Настроек
        String username = Settings.getNick();
        String forgeId = Client.getInstance().getClientManifest().forgeVersionId;
        String vanilaId = Client.getInstance().getClientManifest().vanillaVersionId;
        String gamePath = Settings.getPathToMinecraftFolder().toString();
        String ram = Integer.toString(Settings.getRAM());

        // Запускаем в отдельном потоке, чтобы UI не лагал
        if (!canceled) new Thread(() -> {
            try {
                // 1. Всегда генерируем свежий файл аргументов
                System.out.println(">>> Подготовка аргументов...");
                ArgsGenerator argsGenerator = new ArgsGenerator(gamePath);
                argsGenerator.generateArgsFile(forgeId, vanilaId, username, ram);
                Path argsFile = Paths.get(gamePath, "versions", "args.txt");
                launchMinecraft(argsFile, gamePath);

            } catch (Exception e) {
                Platform.runLater(() -> new ErrorAlert("Ошибка запуска: " + e.getMessage()).show());
            }
        }).start();
        else canceled = false;
    }

    @FXML
    public void handlerButtonSaveNick(){
        String nickname = field_nick.getText();
        Settings.setNick(nickname);
        try {
            Settings.saveSettings();
        } catch (IOException e) {
            new ErrorAlert("Что-то пошло не так " + e.getMessage());
        }
    }

    @FXML
    public void handlerButtonSettings() {
        try {
            changeScene();
        } catch (IOException e) {
            new ErrorAlert("Не удалось открыть окно настроек. " + e.getMessage());
        }
    }

    @FXML
    public void handlerButtonRefresh() {
        try {
            Client.getClient();
            Client.getClient().checkConnection();
        } catch (IOException e) {
            if (Client.getInstance() != null) Client.getInstance().socketClose();
            global_version_build.setText("Нет соединения с сервером");
            new ErrorAlert("Не удалось установить соединение с сервером.");
        }

        updateDisplayCurrentVersion();
    }

    @FXML
    public void handlerButtonRepair() {
        // Получаем путь к файлу манифеста
        Path manifestPath = Settings.getPathToMinecraftFolder().resolve("manifest.json");

        try {
            if (Files.exists(manifestPath)) {
                Files.delete(manifestPath);

                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.setTitle("Восстановление");
                alert.setHeaderText(null);
                alert.setContentText("Локальный манифест удален. Нажмите «Начать игру», чтобы проверить и восстановить файлы.");
                alert.showAndWait();
            } else {
                new ErrorAlert("Файл манифеста не найден.").show();
            }
        } catch (IOException e) {
            new ErrorAlert("Не удалось удалить файл: " + e.getMessage()).show();
        }

        handlerButtonRefresh();
    }

    @FXML
    public void handlerButtonOpenFolder() {
        // Получаем путь к папке из настроек
        File folder = Settings.getPathToMinecraftFolder().toFile();

        try {
            // Проверяем, существует ли папка. Если нет — создаем её
            if (!folder.exists()) {
                folder.mkdirs();
            }

            // Проверяем, поддерживается ли Desktop в данной системе
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(folder);
            } else {
                new ErrorAlert("Ваша операционная система не поддерживает автоматическое открытие папок.").show();
            }
        } catch (IOException e) {
            new ErrorAlert("Не удалось открыть папку: " + e.getMessage()).show();
        }
    }

    @FXML
    public void imageStreamerAshir() {
        try {
            Desktop.getDesktop().browse(new URI("https://www.twitch.tv/ashir_747"));
        } catch (Exception ignored) {
        }
    }

    @FXML
    public void imageStreamerWulf() {
        try {
            Desktop.getDesktop().browse(new URI("https://www.twitch.tv/iwolfcat"));
        } catch (Exception ignored) {
        }
    }

    @FXML
    public void imageStreamerAsakypa() {
        try {
            Desktop.getDesktop().browse(new URI("https://www.twitch.tv/asakypa"));
        } catch (Exception ignored) {
        }
    }

    @FXML
    public void imageStreamerZic() {
        try {
            Desktop.getDesktop().browse(new URI("https://www.twitch.tv/mrzic_tcoa"));
        } catch (Exception ignored) {
        }
    }

    @FXML
    public void imageStreamerZoro() {
        try {
            Desktop.getDesktop().browse(new URI("https://www.twitch.tv/zorold12"));
        } catch (Exception ignored) {
        }
    }

    public static void setCanceled(boolean canceled) {
        MainController.canceled = canceled;
    }

    @FXML
    public void initialize() {
        if (Settings.getNick() != null){
            field_nick.setText(Settings.getNick());
        }

        label_version.setText("Ver " + Settings.getLauncherVersion());
        updateDisplayCurrentVersion();

        button_start.disableProperty().bind(
                AppState.statusProperty().isEqualTo(AppState.Status.DISCONNECTED)
        );
        button_only_download.disableProperty().bind(
                AppState.statusProperty().isEqualTo(AppState.Status.DISCONNECTED)
        );

        if (Client.getInstance() != null) {
            global_version_build.setText("Доступная версия сборки: " +
                    Client.getInstance().getServerManifest().packVersion);
        }

        AppState.statusProperty().addListener((obs, oldStatus, newStatus) -> {
            switch (newStatus) {
                case DISCONNECTED:
                    Platform.runLater(() -> global_version_build.setText("Нет соединения с сервером"));
                    break;
                case CONNECTED:
                    Platform.runLater(() -> global_version_build.setText("Доступная версия сборки: " +
                            Client.getInstance().getServerManifest().packVersion));
                    break;
                case FINISHED:
                    Platform.runLater(() -> local_version_build.setText("Ваша версия сборки: " +
                            Client.getInstance().getClientManifest().packVersion));
            }
        });

        try {
            Client.getClient();
        } catch (IOException e) {
            if (Client.getInstance() != null) Client.getInstance().socketClose();
            global_version_build.setText("Нет соединения с сервером");
            new ErrorAlert("Не удалось установить соединение с сервером.");
        }
    }

    public void changeScene() throws IOException {
        Parent root = FXMLLoader.load(Objects.requireNonNull(getClass().getResource("/fxml/SettingsWindow.fxml")));
        Scene scene = new Scene(root);
        Stage stage = (Stage) button_start.getScene().getWindow();
        stage.setScene(scene);
    }

    private void showConfirmationDialog() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Актуальная версия");
        alert.setHeaderText(null);
        alert.setContentText("Сборка уже установлена");
    }

    private void showProgressDialog() throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/ProgressDialog.fxml"));
        Parent root = loader.load();

        ProgressDialogController controller = loader.getController();

        Stage stage = new Stage();
        stage.setTitle("Прогресс выполнения");
        stage.setScene(new Scene(root));
        stage.setResizable(false);

        stage.setOnCloseRequest(event -> {
            event.consume();
            controller.handleCancel();
        });

        Stage owner = (Stage) button_start.getScene().getWindow();
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.initOwner(owner);

        Rectangle2D screenBounds = Screen.getPrimary().getBounds();
        double width = screenBounds.getWidth();
        double height = screenBounds.getHeight();

        stage.setWidth(width * 0.3);
        stage.setHeight(height * 0.3);
        stage.setX(width / 2 - stage.getWidth() / 2);
        stage.setY(height / 2 - stage.getHeight() / 2);

        stage.showAndWait();
    }

    public void updateDisplayCurrentVersion(){
        Manifest initClientManifest;
        try {
            initClientManifest = ManifestUtils.getManifest(Settings.getPathToMinecraftFolder());
        } catch (IOException e) {
            try {
                initClientManifest = ManifestUtils.createManifest(Settings.getPathToMinecraftFolder());
            } catch (IOException ex) {
                throw new RuntimeException(ex);
            }
        }
        String space = "";
        if (initClientManifest.packVersion.length() > 11) {
            space = "\n\t";
        }

        local_version_build.setText("Ваша версия сборки: " + space + initClientManifest.packVersion);
    }

    private void launchMinecraft(Path argsFile, String gamePath) throws IOException {
        // Путь к Java. В идеале лучше указывать полный путь к java.exe в папке рантайма
        // Если Java прописана в переменных окружения, достаточно просто "java"
        String javaExecutable = gamePath + "/runtime/bin/java.exe";

        if (!Files.exists(Paths.get(javaExecutable))) {
            new ErrorAlert("Java не найдена");
            return;
        }

        // Формируем команду запуска через @файл
        ProcessBuilder pb = new ProcessBuilder(
                javaExecutable,
                "@" + argsFile.toAbsolutePath()
        );

        // Устанавливаем рабочую директорию (ОБЯЗАТЕЛЬНО для модов типа FancyMenu)
        pb.directory(new File(gamePath));

        // Перенаправляем лог игры в консоль IDE (для отладки)
        pb.inheritIO();

        System.out.println(">>> ЗАПУСК ИГРЫ...");
        pb.start();
    }
}

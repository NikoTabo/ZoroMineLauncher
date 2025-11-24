package zoro.controllers;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.Button;
import javafx.stage.Screen;
import javafx.stage.Stage;
import zoro.ErrorAlert;
import zoro.client.Client;
import zoro.AppState;
import zoro.config.Settings;
import zoro.exceptions.FileTransferException;

import java.awt.*;
import java.io.IOException;
import java.net.URI;
import java.util.Objects;
import java.util.Optional;

public class MainController {
    @FXML
    Label local_version_build;
    @FXML
    Label global_version_build;
    @FXML
    Button button_build_download;
    @FXML
    Button button_mod_download;

    @FXML
    public void handlerButtonBuildDownload(){
        if (!showConfirmationDialog("Скачивание сборки",
                "Вы уверены, что хотите скачать сборку? " +
                        "Это действие сначала удалит все файлы в папке с майнкрафтом!")) return;

        new Thread(() -> {
            try {
                Client.getClient().getBuild();
            } catch (IOException e) {
                Platform.runLater(() -> {
                    new ErrorAlert("Не удалось установить соединение с сервером.");
                });
                if (Client.getInstance() != null) Client.getInstance().socketClose();
            } catch (FileTransferException e) {
                Platform.runLater(() -> {
                    new ErrorAlert("Не удалось сохранить файл. " + e.getMessage());
                });
            }
        }).start();

        try {
            showProgressDialog();
        } catch (IOException e) {
            new ErrorAlert("Не удалось открыть окно прогресса. " + e.getMessage());
        }
    }

    @FXML
    public void handlerButtonModDownload(){
        if (!showConfirmationDialog("Скачивание модов",
                "Вы уверены, что хотите скачать моды? " +
                        "Это действие удалит старые моды, которых нет в списке исключений.")) return;

        new Thread(() -> {
            try {
                Client.getClient().getMods();
            } catch (IOException e) {
                Platform.runLater(() -> {
                    new ErrorAlert("Не удалось установить соединение с сервером.");
                });
                if (Client.getInstance() != null) Client.getInstance().socketClose();
            } catch (FileTransferException e) {
                Platform.runLater(() -> {
                    new ErrorAlert("Не удалось сохранить файл. " + e.getMessage());
                });
            }
        }).start();

        try {
            showProgressDialog();
        } catch (IOException e) {
            new ErrorAlert("Не удалось открыть окно прогресса. " + e.getMessage());
        }
    }

    @FXML
    public void handlerButtonSettings(){
        try {
            changeScene();
        } catch (IOException e) {
            new ErrorAlert("Не удалось открыть окно настроек. " + e.getMessage());
        }
    }

    @FXML
    public void handlerButtonRefresh(){
        try {
            Client.getClient();
            Client.getClient().checkConnection();
        } catch (IOException e) {
            if (Client.getInstance() != null) Client.getInstance().socketClose();
            global_version_build.setText("Нет соединения с сервером");
            new ErrorAlert("Не удалось установить соединение с сервером.");
        }
    }

    @FXML
    public void imageStreamerAshir(){
        try {
            Desktop.getDesktop().browse(new URI("https://www.twitch.tv/ashir_747"));
        } catch (Exception ignored) {}
    }

    @FXML
    public void imageStreamerWulf(){
        try {
            Desktop.getDesktop().browse(new URI("https://www.twitch.tv/iwolfcat"));
        } catch (Exception ignored) {}
    }

    @FXML
    public void imageStreamerAsakypa(){
        try {
            Desktop.getDesktop().browse(new URI("https://www.twitch.tv/asakypa"));
        } catch (Exception ignored) {}
    }

    @FXML
    public void imageStreamerZic(){
        try {
            Desktop.getDesktop().browse(new URI("https://www.twitch.tv/mrzic_tcoa"));
        } catch (Exception ignored) {}
    }

    @FXML
    public void imageStreamerZoro(){
        try {
            Desktop.getDesktop().browse(new URI("https://www.twitch.tv/zorold12"));
        } catch (Exception ignored) {}
    }

    @FXML
    public void initialize(){
        local_version_build.setText(local_version_build.getText() + " " + Settings.getCurrentVersion());

        button_build_download.disableProperty().bind(
                AppState.statusProperty().isEqualTo(AppState.Status.DISCONNECTED)
        );
        button_mod_download.disableProperty().bind(
                AppState.statusProperty().isEqualTo(AppState.Status.DISCONNECTED)
        );

        AppState.statusProperty().addListener((obs, oldStatus, newStatus) -> {
            switch (newStatus) {
                case DISCONNECTED:
                    Platform.runLater(() -> global_version_build.setText("Нет соединения с сервером"));
                    break;
                case CONNECTED:
                    Platform.runLater(() ->  global_version_build.setText("Доступная версия сборки: " + Client.getVersion()));

                    break;
                case FINISHED:
                    Settings.setCurrentVersion(Client.getVersion());
                    try {
                        Settings.saveSettings();
                    } catch (IOException ignored) {
                    }
                    Platform.runLater(() -> local_version_build.setText("Ваша версия сборки: " + Client.getVersion()));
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
        Stage stage = (Stage) button_build_download.getScene().getWindow();
        stage.setScene(scene);
    }

    private boolean showConfirmationDialog(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);

        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ButtonType.OK;
    }

    private void showProgressDialog() throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/ProgressDialog.fxml"));
        Parent root = loader.load();

        Stage stage = new Stage();
        stage.setTitle("Прогресс выполнения");
        stage.setScene(new Scene(root));
        stage.setResizable(false);

        Rectangle2D screenBounds = Screen.getPrimary().getBounds();
        double width = screenBounds.getWidth();
        double height = screenBounds.getHeight();

        stage.setWidth(width * 0.3);
        stage.setHeight(height * 0.3);
        stage.setX(width / 2 - stage.getWidth() / 2);
        stage.setY(height / 2 - stage.getHeight() / 2);

        stage.showAndWait();
    }
}

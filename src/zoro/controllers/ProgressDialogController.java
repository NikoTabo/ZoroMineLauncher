package zoro.controllers;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.stage.Stage;
import zoro.AppState;
import zoro.client.Client;

import java.io.IOException;

public class ProgressDialogController {
    @FXML
    Label status_label;
    @FXML
    ProgressBar progress_bar_exe;
    @FXML
    Button button_exit;
    private boolean taskComplete = false;

    @FXML
    public void handleCancel() {
        if (!taskComplete) {
            status_label.setText("Статус: Отмена");
            MainController.setCanceled(true);
            try {
                Client.getClient().setStopFlag();
            } catch (IOException ignore) {
            }
        } else {
           button_exit.setText("Отмена");
        }

        Stage stage = (Stage) status_label.getScene().getWindow();
        if (stage != null) {
            stage.close();
        }
        AppState.setStatus(AppState.Status.CONNECTED);
    }

    @FXML
    public void initialize() {
        if (AppState.getStatus() == AppState.Status.DOWNLOADING) {
            status_label.setText("Статус: Скачивание");
        }

        AppState.statusProperty().addListener((obs, oldStatus, newStatus) -> {
            switch (newStatus) {
                case DOWNLOADING:
                    Platform.runLater(() -> status_label.setText("Статус: Скачивание"));
                    break;
                case READING:
                    Platform.runLater(() -> status_label.setText("Статус: Чтение"));
                    break;
                case DELETING:
                    Platform.runLater(() -> status_label.setText("Статус: Удаление лишних файлов"));
                    break;
                case FINISHED:
                    AppState.setProgress(0.0);
                    Platform.runLater(() -> {
                        status_label.setText("Статус: Завершено!"); // Устанавливаем текст

                        // Закрывать по кнопке
                        taskComplete = true;
                        button_exit.setText("Ok");
                    });
                    break;
            }
        });

        progress_bar_exe.progressProperty().bind(AppState.progressProperty());
    }
}

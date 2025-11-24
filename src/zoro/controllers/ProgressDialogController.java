package zoro.controllers;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.stage.Stage;
import javafx.util.Duration;
import zoro.AppState;
import zoro.client.Client;

import java.io.IOException;

public class ProgressDialogController {
    @FXML
    Label status_label;
    @FXML
    ProgressBar progress_bar_exe;

    @FXML
    public void handleCancel() {
        status_label.setText("Статус: Отмена");
        try {
            Client.getClient().setStopFlag();
        } catch (IOException ignore) {
        }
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
                case FINISHED:
                    AppState.setProgress(0.0);
                    Platform.runLater(() -> {
                        status_label.setText("Статус: Завершено!"); // Устанавливаем текст

                        PauseTransition delay = new PauseTransition(Duration.seconds(1));
                        delay.setOnFinished(event -> {
                            Stage stage = (Stage) status_label.getScene().getWindow();
                            if (stage != null) {
                                stage.close();
                            }
                            AppState.setStatus(AppState.Status.CONNECTED);
                        });
                        delay.play();
                    });
                    break;
            }
        });

        progress_bar_exe.progressProperty().bind(AppState.progressProperty());
    }
}

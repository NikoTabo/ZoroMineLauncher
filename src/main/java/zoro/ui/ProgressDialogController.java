package zoro.ui;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import zoro.application.SyncPhase;

/**
 * Окно прогресса: отражает реальные фазы синхронизации и позволяет отменить операцию.
 */
public class ProgressDialogController implements ContextAware {
    @FXML
    private Label status_label;
    @FXML
    private ProgressBar progress_bar_exe;
    @FXML
    private Button button_exit;

    private AppContext context;

    @Override
    public void setContext(AppContext context) {
        this.context = context;
        progress_bar_exe.progressProperty().bind(context.progressProperty());
        status_label.textProperty().bind(context.phaseProperty().map(ProgressDialogController::describe));
        context.phaseProperty().addListener((obs, old, phase) -> updateCancelState(phase));
        updateCancelState(context.phaseProperty().get());
    }

    @FXML
    public void handleCancel() {
        button_exit.setDisable(true);
        // textProperty привязан к фазе — отвязываем, чтобы показать немедленный отклик
        status_label.textProperty().unbind();
        status_label.setText("Статус: отмена…");
        context.navigator().cancelCurrent();
    }

    private void updateCancelState(SyncPhase phase) {
        boolean running = phase == SyncPhase.CONNECTING || phase == SyncPhase.READING
                || phase == SyncPhase.DOWNLOADING || phase == SyncPhase.DELETING || phase == SyncPhase.IDLE;
        button_exit.setDisable(!running);
    }

    private static String describe(SyncPhase phase) {
        return switch (phase) {
            case IDLE -> "Статус: подготовка…";
            case CONNECTING -> "Статус: подключение к серверу…";
            case READING -> "Статус: чтение манифеста…";
            case DOWNLOADING -> "Статус: скачивание файлов…";
            case DELETING -> "Статус: удаление устаревших файлов…";
            case FINISHED -> "Статус: завершено";
            case CANCELED -> "Статус: отменено";
            case FAILED -> "Статус: ошибка";
        };
    }
}

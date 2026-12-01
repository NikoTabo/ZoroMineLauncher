package zoro.ui.dialogs;

import javafx.scene.control.Alert;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.awt.Desktop;
import java.net.URI;

/**
 * Диалоги с сообщениями.
 */
public final class Dialogs {
    private static final String SUPPORT_URL = "https://t.me/+UrX-DzJ8MQBjNmZi";

    private Dialogs() {
    }

    public static void error(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Ошибка");
        alert.setHeaderText(message);

        Hyperlink link = new Hyperlink("Связаться с администрацией");
        link.setOnAction(event -> {
            try {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().browse(new URI(SUPPORT_URL));
                }
            } catch (Exception ignored) {
                // ссылка недоступна — не критично
            }
        });

        VBox content = new VBox(10);
        content.getChildren().addAll(new Label("Пожалуйста, обратитесь к администраторам."), link);
        alert.getDialogPane().setContent(content);
        alert.showAndWait();
    }

    public static void info(String header, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(header);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}

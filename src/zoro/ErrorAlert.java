package zoro;

import javafx.scene.control.Alert;
import javafx.scene.control.Hyperlink;
import javafx.scene.layout.VBox;

import java.awt.*;
import java.net.URI;

public class ErrorAlert extends Alert {
    public ErrorAlert(String message) {
        super(Alert.AlertType.ERROR);

        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Ошибка");
        alert.setHeaderText(message);

        Hyperlink link = new Hyperlink("Связаться с администрацией");
        link.setOnAction(ee -> {
            try {
                Desktop.getDesktop().browse(new URI("https://t.me/+UrX-DzJ8MQBjNmZi"));
            } catch (Exception ignored) {}
        });

        VBox content = new VBox();
        content.setSpacing(10);
        content.getChildren().addAll(
                new javafx.scene.control.Label("Пожалуйста, обратитесь к администраторам."),
                link
        );

        alert.getDialogPane().setContent(content);
        alert.showAndWait();
    }
}

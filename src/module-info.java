module ZoroModDownloader {
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.graphics;
    requires java.desktop;
    opens zoro.controllers to javafx.fxml;
    opens zoro.client to javafx.fxml;
    opens zoro.config to javafx.fxml;
    opens zoro.exceptions to javafx.fxml;
    opens zoro to javafx.fxml;

    exports zoro;
}
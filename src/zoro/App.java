package zoro;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import zoro.config.Settings;
import zoro.client.Client;

import java.io.IOException;
import java.util.Objects;

public class App extends Application{
    @Override
    public void start(Stage primaryStage) throws Exception {
        boolean badConfig = false, missingConfig = false;
        try {
            Settings.init();
        } catch(IllegalArgumentException exception) {
            badConfig = true;
            Settings.saveDefaults();
            Settings.loadSettings();

        } catch (IOException e) {
            missingConfig = true;
        }

        primaryStage.setOnCloseRequest((WindowEvent event) -> {
            try {
                if (AppState.getStatus() != AppState.Status.DISCONNECTED)
                    Client.getClient().socketClose();

            } catch (IOException ignored) {}
        });

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/MainWindow.fxml"));
        Parent root = null;
        try {
            root = loader.load();
        } catch (Exception e) {
            e.printStackTrace();
        }

        Scene scene = new Scene(root);
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("/styles/MainStyle.css")).toExternalForm());

        Image icon = new Image(Objects.requireNonNull(getClass().getResourceAsStream("/img/MainIcon.jpg")));

        primaryStage.setScene(scene);
        primaryStage.setTitle("Zoro Mod Downloader");
        Rectangle2D screenBounds = Screen.getPrimary().getBounds();
        double width = screenBounds.getWidth();
        double height = screenBounds.getHeight();
        primaryStage.setWidth(width * 0.5);
        primaryStage.setHeight(height * 0.6);
        primaryStage.setX(width / 2 - primaryStage.getWidth() / 2);
        primaryStage.setY(height / 2 - primaryStage.getHeight() / 2);
        primaryStage.setMinHeight(height * 0.6);
        primaryStage.setMinWidth(width * 0.5);
        primaryStage.getIcons().add(icon);

        if (badConfig){
            new ErrorAlert("Ошибка в конфигурационном файле. Настройте заново.");
            root = FXMLLoader.load(Objects.requireNonNull(getClass().getResource("/fxml/SettingsWindow.fxml")));
            scene = new Scene(root);
            primaryStage.setScene(scene);
        } else if (missingConfig){
            new ErrorAlert("Не удалось получить файл с настройками.");
            Platform.exit();
        }

        primaryStage.show();
    }
}
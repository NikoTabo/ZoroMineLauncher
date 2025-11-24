package zoro.controllers;

import javafx.stage.DirectoryChooser;
import zoro.config.Settings;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import zoro.ErrorAlert;

import java.io.File;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.Objects;

public class SettingsController {
    @FXML
    Button button_back;
    @FXML
    Button button_set_exceptions;
    @FXML
    TextField text_field_path_mine;
    @FXML
    TextField text_field_ip;
    @FXML
    TextField text_field_port;

    @FXML
    public void handleButtonBack(){
        try {
            Settings.setPathToMinecraftFolder(Paths.get(text_field_path_mine.getText()));
            Settings.setServerIP(text_field_ip.getText());
            Settings.setPort(Integer.parseInt(text_field_port.getText()));
            Settings.saveSettings();
            changeScene();
        } catch (IllegalArgumentException ex) {
            new ErrorAlert("Не верный формат данных");
        }
        catch (IOException e) {
            new ErrorAlert("Не удалось открыть основное окно. " + e.getMessage());
        }
    }

    @FXML
    public void handleButtonSetExceptions(){
        try {
            openSetExceptions();
        } catch (IOException e) {
            new ErrorAlert("Не удалось открыть окно исключений. " + e.getMessage());
        }
    }

    @FXML
    public void handleObserve(){
        DirectoryChooser directoryChooser = new DirectoryChooser();
        directoryChooser.setTitle("Выберите директорию");
        File defaultDir = new File(System.getProperty("user.home") + "/AppData/Roaming/.minecraft");
        if (defaultDir.exists() && defaultDir.isDirectory()) {
            directoryChooser.setInitialDirectory(defaultDir);
        }

        File selectedFile = directoryChooser.showDialog(null);

        if (selectedFile != null) {
            String filePath = selectedFile.getAbsolutePath();
            text_field_path_mine.setText(filePath);
        } else {
            new ErrorAlert("Файл не выбран.");
        }
    }

    @FXML
    public void initialize(){
        text_field_path_mine.setText(String.valueOf(Settings.getPathToMinecraftFolder()));
        text_field_ip.setText(String.valueOf(Settings.getServerIP()));
        text_field_port.setText(String.valueOf(Settings.getPort()));
    }

    public void changeScene() throws IOException {
        Parent root = FXMLLoader.load(Objects.requireNonNull(getClass().getResource("/fxml/MainWindow.fxml")));
        Scene scene = new Scene(root);
        Stage stage = (Stage) button_back.getScene().getWindow();
        stage.setScene(scene);
    }

    public void openSetExceptions() throws IOException {
        Parent root = FXMLLoader.load(Objects.requireNonNull(getClass().getResource("/fxml/ModExceptionList.fxml")));
        Scene scene = new Scene(root);
        Stage stage = (Stage) button_back.getScene().getWindow();
        stage.setScene(scene);
    }
}

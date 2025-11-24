package zoro.controllers;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyEvent;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import zoro.ErrorAlert;
import zoro.config.Settings;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Objects;

public class ModExceptionListController {
    @FXML
    Button button_cancel;
    @FXML
    Button button_ok;
    @FXML
    Button button_add_mod;
    @FXML
    ListView<String> list_view_files;
    private ArrayList<String> modExceptionList;

    @FXML
    public void handleCancel() {
        try {
            changeScene();
        } catch (IOException e) {
            new ErrorAlert("Не удалось открыть окно с настройками. " + e.getMessage());
        }
    }

    @FXML
    public void handleOk() {
        try {
            Settings.setModExceptionList(modExceptionList);
            changeScene();
        } catch (IOException e) {
            new ErrorAlert("Не удалось открыть окно с настройками. " + e.getMessage());
        }
    }

    @FXML
    public void handleAddMod() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Выберите файл");
        File defaultDir = new File(Settings.getPathToMinecraftFolder().toString());
        if (defaultDir.exists()){
            fileChooser.setInitialDirectory(new File(Settings.getPathToMinecraftFolder().toString()));
        }

        File selectedFile = fileChooser.showOpenDialog(null);

        if (selectedFile != null) {
            if (list_view_files.getItems().get(0).equals("Нет исключений.")) {
                list_view_files.getItems().clear();
            }
            String file = selectedFile.getName();
            list_view_files.getItems().add(file);
            modExceptionList.add(file);
        } else {
            new ErrorAlert("Файл не выбран.");
        }
    }

    @FXML
    public void handleRemoveMod(KeyEvent keyEvent) {
        String selectedItem = list_view_files.getSelectionModel().getSelectedItem();
        if (keyEvent.getCode().toString().equals("DELETE")) {
            list_view_files.getItems().remove(selectedItem);
            modExceptionList.remove(selectedItem);
        }
    }

    @FXML
    public void initialize() {
        list_view_files.getItems().clear();
        try {
            modExceptionList = Settings.getModExceptionList();
        } catch (IOException ignore) {
        }
        if (!modExceptionList.isEmpty()) {
            for (String modException : modExceptionList) {
                list_view_files.getItems().add(modException);
            }
        } else {
            list_view_files.getItems().add("Нет исключений.");
        }
    }

    public void changeScene() throws IOException {
        Parent root = FXMLLoader.load(Objects.requireNonNull(getClass().getResource("/fxml/SettingsWindow.fxml")));
        Scene scene = new Scene(root);
        Stage stage = (Stage) button_cancel.getScene().getWindow();
        stage.setScene(scene);
    }
}

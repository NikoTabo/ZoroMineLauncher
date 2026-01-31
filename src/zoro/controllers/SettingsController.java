package zoro.controllers;

import com.sun.management.OperatingSystemMXBean;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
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
import java.lang.management.ManagementFactory;
import java.nio.file.Paths;
import java.util.Objects;

public class SettingsController {
    @FXML
    Button button_back;
    @FXML
    TextField text_field_path_mine;
    @FXML
    TextField text_field_ip;
    @FXML
    TextField text_field_port;
    @FXML
    Spinner<Integer> spinner_operative_count;

    @FXML
    public void handleButtonBack(){
        try {
            Settings.setPathToMinecraftFolder(Paths.get(text_field_path_mine.getText()));
            Settings.setServerIP(text_field_ip.getText());
            Settings.setPort(Integer.parseInt(text_field_port.getText()));
            Settings.setRAM(spinner_operative_count.getValue());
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
    public void initialize() {
        text_field_path_mine.setText(String.valueOf(Settings.getPathToMinecraftFolder()));
        text_field_ip.setText(Settings.getServerIP());
        text_field_port.setText(String.valueOf(Settings.getPort()));

        long totalRam = getTotalRamMb();

        int minRam = 6144; // 6 ГБ
        int maxRam = (int) Math.max(minRam, totalRam - 1024); // минимум 1 ГБ системе
        int step = 512;

        SpinnerValueFactory.IntegerSpinnerValueFactory valueFactory =
                new SpinnerValueFactory.IntegerSpinnerValueFactory(
                        minRam,
                        maxRam,
                        Settings.getRAM(), // 👈 значение по умолчанию
                        step
                );

        spinner_operative_count.setValueFactory(valueFactory);
        spinner_operative_count.setEditable(false);
    }

    public void changeScene() throws IOException {
        Parent root = FXMLLoader.load(Objects.requireNonNull(getClass().getResource("/fxml/MainWindow.fxml")));
        Scene scene = new Scene(root);
        Stage stage = (Stage) button_back.getScene().getWindow();
        stage.setScene(scene);
    }

    private long getTotalRamMb() {
        OperatingSystemMXBean os =
                (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        return os.getTotalPhysicalMemorySize() / 1024 / 1024;
    }
}

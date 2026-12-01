package zoro.ui;

import com.sun.management.OperatingSystemMXBean;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.stage.DirectoryChooser;
import zoro.config.AppSettings;
import zoro.ui.dialogs.Dialogs;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Настройки лаунчера: папка игры, адрес сервера, порт и выделяемая память.
 */
public class SettingsController implements ContextAware {
    private static final int MIN_RAM_MB = 6144;
    private static final int RAM_STEP_MB = 512;

    @FXML
    private Button button_back;
    @FXML
    private TextField text_field_path_mine;
    @FXML
    private TextField text_field_ip;
    @FXML
    private TextField text_field_port;
    @FXML
    private Spinner<Integer> spinner_operative_count;

    private AppContext context;

    @Override
    public void setContext(AppContext context) {
        this.context = context;
        AppSettings settings = context.settings();

        text_field_path_mine.setText(settings.minecraftFolder().toString());
        text_field_ip.setText(settings.serverIp());
        text_field_port.setText(String.valueOf(settings.port()));

        int maxRam = (int) Math.max(MIN_RAM_MB, totalRamMb() - 1024);
        int initial = Math.min(Math.max(settings.ramMb(), MIN_RAM_MB), maxRam);
        spinner_operative_count.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(MIN_RAM_MB, maxRam, initial, RAM_STEP_MB));
        spinner_operative_count.setEditable(false);
    }

    @FXML
    public void handleButtonBack() {
        Path folder = Paths.get(text_field_path_mine.getText().trim());
        int port;
        try {
            port = Integer.parseInt(text_field_port.getText().trim());
        } catch (NumberFormatException e) {
            Dialogs.error("Порт должен быть числом.");
            return;
        }
        if (port < 1 || port > 65535) {
            Dialogs.error("Порт должен быть в диапазоне 1–65535.");
            return;
        }
        String ip = text_field_ip.getText().trim();
        if (ip.isEmpty()) {
            Dialogs.error("Укажите IP сервера.");
            return;
        }
        if (folder.toString().isEmpty()) {
            Dialogs.error("Укажите папку игры.");
            return;
        }
        if (!Files.exists(folder)) {
            try {
                Files.createDirectories(folder);
            } catch (Exception e) {
                Dialogs.error("Не удалось создать папку игры: " + e.getMessage());
                return;
            }
        }

        context.updateSettings(context.settings()
                .withMinecraftFolder(folder)
                .withServer(ip, port)
                .withRam(spinner_operative_count.getValue()));
        context.navigator().openMain();
        context.navigator().refreshConnection();
    }

    @FXML
    public void handleObserve() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Выберите директорию");

        Path current = Paths.get(text_field_path_mine.getText().trim());
        if (Files.isDirectory(current)) {
            chooser.setInitialDirectory(current.toFile());
        }

        File selected = chooser.showDialog(button_back.getScene().getWindow());
        if (selected != null) {
            text_field_path_mine.setText(selected.getAbsolutePath());
        }
    }

    private static long totalRamMb() {
        OperatingSystemMXBean os =
                (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        return os.getTotalMemorySize() / 1024 / 1024;
    }
}

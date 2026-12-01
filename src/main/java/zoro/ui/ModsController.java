package zoro.ui;

import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import zoro.application.service.ModCatalogService;
import zoro.domain.model.Manifest;
import zoro.domain.model.ModEntry;
import zoro.domain.model.ModStatus;
import zoro.ui.dialogs.Dialogs;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Окно «Моды»: список управляемых файлов, их состояние и защита от обновления/удаления.
 */
public class ModsController implements ContextAware {
    @FXML
    private TableView<Row> table_mods;
    @FXML
    private TableColumn<Row, String> column_path;
    @FXML
    private TableColumn<Row, String> column_size;
    @FXML
    private TableColumn<Row, String> column_status;
    @FXML
    private TableColumn<Row, Boolean> column_protected;
    @FXML
    private TextField field_search;
    @FXML
    private Button button_refresh;
    @FXML
    private Label label_summary;

    private final ObservableList<Row> rows = FXCollections.observableArrayList();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "zoro-mods");
        thread.setDaemon(true);
        return thread;
    });

    private AppContext context;
    private Manifest server;
    private ModCatalogService catalog;

    @Override
    public void setContext(AppContext context) {
        this.context = context;

        column_path.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().path));
        column_size.setCellValueFactory(data -> new SimpleStringProperty(formatSize(data.getValue().size)));
        column_status.setCellValueFactory(data -> data.getValue().statusText);
        column_protected.setCellValueFactory(data -> data.getValue().protectedByUser);
        column_protected.setCellFactory(column -> new TableCell<Row, Boolean>() {
            private final CheckBox box = new CheckBox();

            {
                box.setOnAction(event -> {
                    // Строка берётся из ячейки: при активном фильтре индекс не совпадает с rows.
                    Row row = getTableRow() == null ? null : getTableRow().getItem();
                    if (row != null) {
                        toggleProtection(row, box.isSelected());
                    }
                });
            }

            @Override
            protected void updateItem(Boolean value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) {
                    setGraphic(null);
                    return;
                }
                box.setSelected(value);
                setGraphic(box);
            }
        });
        table_mods.setPlaceholder(new Label("Список модов пуст"));

        FilteredList<Row> filtered = new FilteredList<>(rows, row -> true);
        field_search.textProperty().addListener((obs, old, query) -> {
            String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
            filtered.setPredicate(row -> needle.isEmpty()
                    || row.path.toLowerCase(Locale.ROOT).contains(needle)
                    || describe(row.status()).toLowerCase(Locale.ROOT).contains(needle));
        });
        table_mods.setItems(filtered);
    }

    /** Привязывает окно к серверному манифесту и запускает первичную загрузку списка. */
    public void bind(Manifest server) {
        this.server = server;
        reload();
    }

    /** Освобождает ресурсы при закрытии окна. */
    public void shutdown() {
        worker.shutdownNow();
    }

    @FXML
    public void handlerRefresh() {
        reload();
    }

    private void reload() {
        if (server == null) {
            return;
        }
        button_refresh.setDisable(true);
        label_summary.setText("Загрузка…");
        worker.submit(() -> {
            try {
                ModCatalogService service = context.modCatalogService();
                List<ModEntry> entries = service.catalog(server);
                Platform.runLater(() -> {
                    catalog = service;
                    rows.setAll(entries.stream().map(Row::new).toList());
                    label_summary.setText(summary(entries));
                    button_refresh.setDisable(false);
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    label_summary.setText("Не удалось прочитать список модов");
                    button_refresh.setDisable(false);
                    Dialogs.error(e.getMessage() == null ? e.toString() : e.getMessage());
                });
            }
        });
    }

    private void toggleProtection(Row row, boolean value) {
        try {
            (catalog != null ? catalog : context.modCatalogService()).setProtected(row.path, value);
            row.setProtected(value);
        } catch (Exception e) {
            Dialogs.error("Не удалось сохранить защиту: " + e.getMessage());
        }
    }

    private static String summary(List<ModEntry> entries) {
        long current = entries.stream().filter(e -> e.status == ModStatus.CURRENT).count();
        long updates = entries.stream().filter(e -> e.status == ModStatus.UPDATE_AVAILABLE
                || e.status == ModStatus.PROTECTED).count();
        long missing = entries.stream().filter(e -> e.status == ModStatus.MISSING).count();
        long conflicts = entries.stream().filter(e -> e.status == ModStatus.CONFLICT).count();
        long unmanaged = entries.stream().filter(e -> e.status == ModStatus.UNMANAGED).count();
        return String.format("Всего: %d · актуально: %d · обновлений: %d · своих модов: %d"
                        + " · отсутствует: %d · изменено вручную: %d",
                entries.size(), current, updates, unmanaged, missing, conflicts);
    }

    private static String describe(ModStatus status) {
        return switch (status) {
            case CURRENT -> "Актуально";
            case UPDATE_AVAILABLE -> "Доступно обновление";
            case PROTECTED -> "Защищено (есть обновление)";
            case CONFLICT -> "Изменён вручную";
            case MISSING -> "Отсутствует";
            case REMOVED_FROM_SERVER -> "Удалён с сервера (будет удалён)";
            case UNMANAGED -> "Ваш мод (лаунчер не трогает)";
        };
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " Б";
        }
        if (bytes < 1024 * 1024) {
            return String.format("%.0f КБ", bytes / 1024.0);
        }
        return String.format("%.1f МБ", bytes / (1024.0 * 1024.0));
    }

    /** Строка таблицы: состояние обновляется точечно, без полного перечитывания списка. */
    public static class Row {
        final String path;
        final long size;
        final SimpleBooleanProperty protectedByUser;
        final SimpleStringProperty statusText;
        private ModStatus status;

        Row(ModEntry entry) {
            this.path = entry.path;
            this.size = entry.size;
            this.status = entry.status;
            this.protectedByUser = new SimpleBooleanProperty(entry.protectedByUser);
            this.statusText = new SimpleStringProperty(describe(entry.status));
        }

        ModStatus status() {
            return status;
        }

        void setProtected(boolean value) {
            protectedByUser.set(value);
            // Защита меняет только пару «есть обновление» ↔ «защищено»: остальные состояния
            // от флажка не зависят.
            if (value && status == ModStatus.UPDATE_AVAILABLE) {
                setStatus(ModStatus.PROTECTED);
            } else if (!value && status == ModStatus.PROTECTED) {
                setStatus(ModStatus.UPDATE_AVAILABLE);
            }
        }

        private void setStatus(ModStatus value) {
            this.status = value;
            this.statusText.set(describe(value));
        }
    }
}

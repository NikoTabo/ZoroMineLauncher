package zoro.ui;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;

import java.io.IOException;
import java.net.URL;

/**
 * Загрузчик FXML, который после инъекции полей передаёт контроллеру {@link AppContext}.
 */
public final class Fxml {
    private Fxml() {
    }

    public static <T> LoadResult<T> load(String resource, AppContext context) throws IOException {
        FXMLLoader loader = new FXMLLoader(resource(resource));
        Parent root = loader.load();

        T controller = loader.getController();
        if (controller instanceof ContextAware aware) {
            // Именно после load(): к этому моменту @FXML-поля уже проставлены.
            aware.setContext(context);
        }
        return new LoadResult<>(root, controller);
    }

    private static URL resource(String path) {
        URL url = Fxml.class.getResource(path);
        if (url == null) {
            throw new IllegalStateException("Ресурс не найден: " + path);
        }
        return url;
    }

    public record LoadResult<T>(Parent root, T controller) {
    }
}

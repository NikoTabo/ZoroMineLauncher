package zoro;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;

public class AppState {
    public enum Status {
        DISCONNECTED,
        CONNECTED,
        DOWNLOADING,
        FINISHED
    }

    private static final ObjectProperty<Status> currentStatus = new SimpleObjectProperty<>(Status.DISCONNECTED);
    private static final DoubleProperty progress = new SimpleDoubleProperty(0.0);

    public static Status getStatus() {
        return currentStatus.get();
    }

    public static void setStatus(Status status) {
        currentStatus.set(status);
    }

    public static ObjectProperty<Status> statusProperty() {
        return currentStatus;
    }

    public static DoubleProperty progressProperty() {
        return progress;
    }

    public static double getProgress() {
        return progress.get();
    }

    public static void setProgress(double value) {
        progress.set(value);
    }
}

package zoro.infrastructure.fs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import zoro.application.ports.StateStore;
import zoro.domain.LauncherException;
import zoro.domain.model.PackState;
import zoro.util.Log;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;

/**
 * Хранит {@link PackState} в JSON в {@code <папка игры>/.zoro/state.json}.
 */
public class JsonStateStore implements StateStore {
    private final Path file;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public JsonStateStore(Path minecraftRoot) {
        this.file = minecraftRoot.resolve(".zoro").resolve("state.json");
    }

    @Override
    public PackState load() {
        if (!Files.exists(file)) {
            return new PackState();
        }
        try {
            PackState state = gson.fromJson(Files.readString(file), PackState.class);
            return state != null ? normalize(state) : new PackState();
        } catch (IOException | RuntimeException e) {
            Log.warn("Не удалось прочитать состояние установки: " + e.getMessage());
            return new PackState();
        }
    }

    /** Защита от повреждённого/устаревшего файла состояния с отсутствующими секциями. */
    private static PackState normalize(PackState state) {
        if (state.ownership == null) {
            state.ownership = new HashMap<>();
        }
        if (state.lastServerFiles == null) {
            state.lastServerFiles = new HashMap<>();
        }
        if (state.protectedPaths == null) {
            state.protectedPaths = new HashSet<>();
        }
        return state;
    }

    @Override
    public void save(PackState state) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, gson.toJson(state));
        } catch (IOException e) {
            throw new LauncherException("Не удалось сохранить состояние установки: " + e.getMessage(), e);
        }
    }
}

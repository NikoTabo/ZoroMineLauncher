package zoro.application.ports;

import zoro.config.AppSettings;

/**
 * Хранилище пользовательских настроек.
 */
public interface SettingsStore {
    AppSettings load();

    void save(AppSettings settings);
}

package zoro.utils;

import zoro.client.Manifest;
import zoro.config.Settings;
import zoro.exceptions.LauncherException;

public class ManifestValidator {
    // Валидация манифеста
    public static boolean validationManifest(
            Manifest serverManifest,
            Manifest clientManifest
    ) throws LauncherException {
        requireManifest(serverManifest);
        requireCompatibleLauncher(serverManifest);
        // Если версии не совпадают, будем обновлять
        return !clientManifest.packVersion.equals(serverManifest.packVersion);
    }

    // Проверка манифеста
    private static void requireManifest(Manifest serverManifest) throws LauncherException {
        if (serverManifest == null)
            throw new LauncherException("Манифест не соответствует стандарту");
    }

    // Проверка версии лаунчера
    private static void requireCompatibleLauncher(
            Manifest serverManifest
    ) throws LauncherException {
        if(!serverManifest.loaderVersion.equals(Settings.getLauncherVersion()))
            throw new LauncherException(
                    "Неподходящая версия лаунчера, необходима версия: " + serverManifest.loaderVersion);
    }
}

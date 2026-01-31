package zoro.utils;

import zoro.client.Manifest;
import zoro.exceptions.LauncherException;

public class ManifestValidator {
    // Валидация манифеста
    public static boolean validationManifest(
            Manifest serverManifest,
            Manifest clientManifest
    ) throws LauncherException {
        requireManifest(serverManifest);
        requireCompatibleLauncher(serverManifest, clientManifest);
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
            Manifest serverManifest,
            Manifest clientManifest
    ) throws LauncherException {
        if(!clientManifest.loaderVersion.equals(serverManifest.loaderVersion))
            throw new LauncherException(
                    "Неподходящая версия лаунчера, необходима версия: " + serverManifest.loaderVersion);
    }
}

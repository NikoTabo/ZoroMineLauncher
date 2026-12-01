package zoro.infrastructure.net;

import zoro.domain.model.ManifestFile;

import java.io.IOException;
import java.util.List;

/**
 * Отправляет запрос {@code ~get_modpack} с перечнем файлов.
 */
@FunctionalInterface
public interface RequestSender {
    void send(List<ManifestFile> files) throws IOException;
}

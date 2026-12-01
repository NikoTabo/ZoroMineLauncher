package zoro.application.ports;

import zoro.domain.model.Manifest;
import zoro.domain.model.ManifestFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Порт взаимодействия с сервером обновлений. Реализуется сетевым адаптером (протокол v1/v2).
 */
public interface UpdateServerClient extends AutoCloseable {
    /** Получить серверный манифест (соединяется при необходимости). */
    Manifest fetchManifest() throws IOException;

    /**
     * Загружает указанные файлы. Для каждого присутствующего файла вызывается
     * {@link FileConsumer#accept} с потоком ровно на длину файла; для отсутствующих на сервере —
     * {@link FileConsumer#missing}.
     */
    void fetchFiles(List<ManifestFile> files, FileConsumer consumer) throws IOException;

    /** Проверка живости соединения. */
    boolean ping() throws IOException;

    /** Закрыть соединение. */
    void close();

    interface FileConsumer {
        void accept(ManifestFile file, InputStream content) throws IOException;

        void missing(ManifestFile file);
    }
}

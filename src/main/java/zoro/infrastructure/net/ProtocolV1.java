package zoro.infrastructure.net;

import zoro.application.ports.UpdateServerClient.FileConsumer;
import zoro.domain.model.ManifestFile;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.List;

/**
 * Legacy-протокол (без пер-файлового обрамления): сервер пишет содержимое файлов подряд,
 * клиент читает ровно {@code size} байт на файл. Повтор при ошибке невозможен без рассинхрона.
 */
public final class ProtocolV1 {
    private ProtocolV1() {
    }

    public static void fetch(DataInputStream in,
                             RequestSender sender,
                             List<ManifestFile> files,
                             FileConsumer consumer) throws IOException {
        sender.send(files);
        for (ManifestFile file : files) {
            BoundedInputStream content = new BoundedInputStream(in, file.size);
            consumer.accept(file, content);
            content.drain();
        }
    }
}

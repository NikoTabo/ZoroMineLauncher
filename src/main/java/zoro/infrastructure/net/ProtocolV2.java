package zoro.infrastructure.net;

import zoro.application.ports.UpdateServerClient.FileConsumer;
import zoro.domain.LauncherException;
import zoro.domain.model.ManifestFile;
import zoro.domain.policy.PathGuard;
import zoro.util.Log;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Протокол v2: на каждый запрошенный файл сервер отвечает {@code present + size + bytes}.
 * Благодаря обрамлению поток можно выровнять после ошибки и повторно запросить только сбойные файлы.
 */
public final class ProtocolV2 {
    private static final int MAX_ATTEMPTS = 3;

    private ProtocolV2() {
    }

    public static void fetch(DataInputStream in,
                             RequestSender sender,
                             List<ManifestFile> files,
                             FileConsumer consumer) throws IOException {
        List<ManifestFile> pending = files;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS && !pending.isEmpty(); attempt++) {
            sender.send(pending);
            List<ManifestFile> failed = readBatch(in, pending, consumer);
            if (!failed.isEmpty()) {
                Log.warn("Повторная загрузка (попытка " + attempt + "): " + names(failed));
            }
            pending = failed;
        }
        if (!pending.isEmpty()) {
            throw new LauncherException("Не удалось загрузить файлы: " + names(pending));
        }
    }

    private static List<ManifestFile> readBatch(DataInputStream in,
                                                List<ManifestFile> files,
                                                FileConsumer consumer) throws IOException {
        List<ManifestFile> failed = new ArrayList<>();
        for (ManifestFile file : files) {
            boolean present = in.readBoolean();
            if (!present) {
                consumer.missing(file);
                continue;
            }
            long size = in.readLong();
            if (size < 0 || size > PathGuard.MAX_FILE_SIZE) {
                throw new IOException("Некорректный размер файла от сервера: " + file.path);
            }
            BoundedInputStream content = new BoundedInputStream(in, size);
            try {
                consumer.accept(file, content);
            } catch (IOException | LauncherException e) {
                failed.add(file);
                Log.warn("Ошибка файла " + file.path + ": " + e.getMessage());
            } finally {
                content.drain();
            }
        }
        return failed;
    }

    private static String names(List<ManifestFile> files) {
        return files.stream().map(file -> file.path).collect(Collectors.joining(", "));
    }
}

package zoro.infrastructure.net;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

/**
 * Поток, ограничивающий чтение заданным числом байт. Позволяет потребителю прочитать ровно
 * содержимое одного файла и затем {@link #drain() дочитать} остаток, чтобы не сбить выравнивание.
 */
final class BoundedInputStream extends InputStream {
    private final InputStream in;
    private long remaining;

    BoundedInputStream(InputStream in, long length) {
        this.in = in;
        this.remaining = length;
    }

    @Override
    public int read() throws IOException {
        if (remaining <= 0) {
            return -1;
        }
        int value = in.read();
        if (value >= 0) {
            remaining--;
        }
        return value;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        if (remaining <= 0) {
            return -1;
        }
        int toRead = (int) Math.min(length, remaining);
        int read = in.read(buffer, offset, toRead);
        if (read > 0) {
            remaining -= read;
        }
        return read;
    }

    @Override
    public long skip(long count) throws IOException {
        long toSkip = Math.min(count, remaining);
        long skipped = in.skip(toSkip);
        remaining -= skipped;
        return skipped;
    }

    @Override
    public int available() throws IOException {
        return (int) Math.min(remaining, in.available());
    }

    @Override
    public void close() {
        // Сознательно не закрываем нижележащий сокет-поток.
    }

    /** Дочитывает непрочитанный остаток текущего файла, чтобы выровнять поток. */
    void drain() throws IOException {
        byte[] buffer = new byte[8192];
        while (remaining > 0) {
            int read = in.read(buffer, 0, (int) Math.min(buffer.length, remaining));
            if (read < 0) {
                throw new EOFException("Поток оборвался до конца файла");
            }
            remaining -= read;
        }
    }
}

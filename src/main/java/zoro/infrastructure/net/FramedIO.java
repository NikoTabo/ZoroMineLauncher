package zoro.infrastructure.net;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Чтение/запись блоков с префиксом длины (для рукопожатия манифеста).
 */
public final class FramedIO {
    public static final int MAX_MANIFEST_BYTES = 64 * 1024 * 1024;

    private FramedIO() {
    }

    public static void writeFramed(DataOutputStream out, byte[] data) throws IOException {
        out.writeInt(data.length);
        out.write(data);
    }

    public static byte[] readFramed(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_MANIFEST_BYTES) {
            throw new IOException("Некорректная длина блока: " + length);
        }
        byte[] data = new byte[length];
        in.readFully(data);
        return data;
    }

    public static String readFramedUtf8(DataInputStream in) throws IOException {
        return new String(readFramed(in), StandardCharsets.UTF_8);
    }

    /** Читает ровно {@code count} байт, бросая {@link EOFException} при обрыве потока. */
    public static void readFully(DataInputStream in, byte[] buffer, int count) throws IOException {
        in.readFully(buffer, 0, count);
    }
}

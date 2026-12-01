package zoro.infrastructure.net;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FramedIOTest {

    @Test
    void roundTripsUtf8Payload() throws IOException {
        String payload = "{\"packVersion\":\"1.2.3\",\"файл\":\"моды\"}";
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        FramedIO.writeFramed(new DataOutputStream(buffer), payload.getBytes(StandardCharsets.UTF_8));

        DataInputStream in = new DataInputStream(new ByteArrayInputStream(buffer.toByteArray()));
        assertEquals(payload, FramedIO.readFramedUtf8(in));
    }

    @Test
    void rejectsNegativeLength() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        new DataOutputStream(buffer).writeInt(-5);

        DataInputStream in = new DataInputStream(new ByteArrayInputStream(buffer.toByteArray()));
        assertThrows(IOException.class, () -> FramedIO.readFramed(in));
    }

    @Test
    void rejectsOversizedLength() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        new DataOutputStream(buffer).writeInt(Integer.MAX_VALUE);

        DataInputStream in = new DataInputStream(new ByteArrayInputStream(buffer.toByteArray()));
        assertThrows(IOException.class, () -> FramedIO.readFramed(in));
    }

    @Test
    void failsOnTruncatedPayload() {
        byte[] truncated = new byte[]{0, 0, 0, 4, 1, 2};
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(truncated));
        assertThrows(IOException.class, () -> FramedIO.readFramed(in));
    }
}

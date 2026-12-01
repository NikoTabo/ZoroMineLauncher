package zoro.infrastructure.net;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.SocketException;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Регрессия: неудачная попытка подключения оставляла в клиенте «мёртвый» сокет, из-за чего
 * следующие вызовы считали соединение живым и возвращали {@code null} вместо ошибки —
 * лаунчер показывал «Нет соединения с сервером», но разблокировал кнопки и молчал о проблеме.
 */
class UpdateClientConnectionTest {

    @Test
    void failedConnectReportsErrorOnEveryAttempt() throws IOException {
        int closedPort = freePort();
        UpdateClient client = new UpdateClient("127.0.0.1", closedPort);
        try {
            for (int attempt = 1; attempt <= 3; attempt++) {
                assertThrows(SocketException.class, client::fetchManifest,
                        "попытка " + attempt + ": клиент обязан сообщать об ошибке, "
                                + "а не отдавать пустой манифест");
            }
        } finally {
            client.close();
        }
    }

    @Test
    void closeOnNeverConnectedClientIsSafe() {
        UpdateClient client = new UpdateClient("127.0.0.1", 1);
        client.close();
        client.close();
    }

    /** Порт, который заведомо никто не слушает: берём свободный и сразу закрываем. */
    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}

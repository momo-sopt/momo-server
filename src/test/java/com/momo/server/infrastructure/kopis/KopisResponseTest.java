package com.momo.server.infrastructure.kopis;

import com.sun.net.httpserver.HttpServer;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KopisResponseTest {

    @ParameterizedTest
    @ValueSource(ints = {401, 503})
    void treatsOversizedErrorResponsesAsHttpFailures(int status) {
        byte[] oversized = new byte[KopisClient.MAX_RESPONSE_BYTES + 1];
        assertThatThrownBy(() -> receiveChunked(status, oversized))
                .isInstanceOf(IllegalStateException.class).isNotInstanceOf(KopisDataException.class)
                .hasMessage("KOPIS HTTP " + status).hasNoCause();
    }

    @Test
    void acceptsChunkedBodyAtTheLimit() throws Exception {
        byte[] body = new byte[KopisClient.MAX_RESPONSE_BYTES];
        body[body.length - 1] = 42;
        assertThat(receiveChunked(200, body)).isEqualTo(body);
    }

    private byte[] receiveChunked(int status, byte[] body) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(status, 0);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        try (var client = new KopisClient("example")) {
            var uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/?service=example");
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).build();
            return client.receive(request);
        } finally {
            server.stop(0);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void cancelsStalledOrOversizedResponsesWithoutContentLength(boolean oversized) throws Exception {
        try (var server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
             var client = new KopisClient("example");
             var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            server.setSoTimeout(4000);
            var uri = URI.create("http://127.0.0.1:" + server.getLocalPort() + "/?service=example");
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(oversized ? 3 : 1)).build();
            var result = executor.submit(() -> client.receive(request));

            try (var socket = server.accept()) {
                socket.setSoTimeout(4000);
                var reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                while (!reader.readLine().isEmpty()) {
                    // 요청 헤더를 끝까지 읽고 응답 연결을 열어 둔다.
                }
                var out = socket.getOutputStream();
                out.write("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                out.write(new byte[oversized ? KopisClient.MAX_RESPONSE_BYTES + 1 : 1]);
                out.flush();

                assertThatThrownBy(() -> result.get(4, TimeUnit.SECONDS)).cause()
                        .isInstanceOf(oversized ? KopisDataException.class : IllegalStateException.class)
                        .hasMessage(oversized ? "KOPIS 응답 크기 초과" : "KOPIS 응답 시간 초과").hasNoCause();
                assertThat(reader.read()).isEqualTo(-1);
            }
        }
    }
}

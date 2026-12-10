package com.livingvoices.dictionaryservice.entry;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

class RecordingAccessTests {
    private HttpServer server;
    private RecordingAccess access;
    private final ConcurrentLinkedQueue<Integer> responses = new ConcurrentLinkedQueue<>();
    private final List<String> tokens = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/recordings/42", exchange -> {
            tokens.add(exchange.getRequestHeaders().getFirst("Authorization"));
            var status = responses.poll();
            exchange.sendResponseHeaders(status == null ? 500 : status, -1);
            exchange.close();
        });
        server.start();
        access = new RecordingAccess(RestClient.builder(), "http://127.0.0.1:" + server.getAddress().getPort(),
                Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofMillis(5), Duration.ofMillis(250));
    }

    @AfterEach
    void close() { server.stop(0); }

    @Test
    void relaysTheCurrentCallersToken() {
        responses.add(200);
        assertThat(access.permits(42, "user-token")).isTrue();
        assertThat(tokens).containsExactly("Bearer user-token");
    }

    @Test
    void retriesTransientFailuresThenAcceptsSuccess() {
        responses.addAll(List.of(503, 503, 200));
        assertThat(access.permits(42, "test")).isTrue();
        assertThat(tokens).hasSize(3);
    }

    @Test
    void deniesClientErrorsAndRedirectsWithoutRetry() {
        for (int status : List.of(400, 401, 403, 404, 302)) {
            responses.add(status);
            assertThat(access.permits(42, "test")).isFalse();
        }
        assertThat(tokens).hasSize(5);
    }

    @Test
    void deniesWhenUnavailableAndRecoversAfterTheCircuitReopensForProbes() throws Exception {
        assertThat(access.permits(42, "test")).isFalse();
        assertThat(tokens).hasSize(3);
        assertThat(access.permits(42, "test")).isFalse();
        assertThat(tokens).hasSize(5);
        assertThat(access.permits(42, "test")).isFalse();
        assertThat(tokens).hasSize(5);
        Thread.sleep(300);
        responses.addAll(List.of(200, 200));
        assertThat(access.permits(42, "test")).isTrue();
        assertThat(access.permits(42, "test")).isTrue();
        assertThat(tokens).hasSize(7);
    }
}

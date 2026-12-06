package com.lotto.common.notify;

import com.lotto.common.notify.SlackWebhookClient.Result;
import com.lotto.common.properties.NotifyProperties;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.json.JsonMapper;

class SlackWebhookClientTest {

    @Test
    void onlyPostsToAllowedWebhooksAndRequiresBoth2xxAndOk() throws IOException {
        final var bodies = new ConcurrentLinkedQueue<String>();
        final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", exchange -> respond(exchange, bodies, 200, "ok"));
        server.createContext("/not-ok", exchange -> respond(exchange, bodies, 200, "invalid_payload"));
        server.createContext("/error", exchange -> respond(exchange, bodies, 500, "ok"));
        server.start();

        try {
            final int port = server.getAddress().getPort();
            final String base = "http://127.0.0.1:" + port;
            assertThat(client(base + "/ok").send("수집 복구")).isEqualTo(Result.SENT);
            assertThat(client(base + "/not-ok").send("수집 복구")).isEqualTo(Result.FAILED);
            assertThat(client(base + "/error").send("수집 복구")).isEqualTo(Result.FAILED);
            for (final String url : List.of("bad url", "https://example.test/",
                    "http://hooks.slack.com/", "https://hooks.slack.com.example.test/",
                    "http://user@127.0.0.1:" + port + "/ok", base + "/ok#fragment")) {
                assertThat(client(url).send("미전송")).isEqualTo(Result.REJECTED);
            }
            assertThat(client(" ").send("미전송")).isEqualTo(Result.SKIPPED);
            final JsonMapper mapper = JsonMapper.builder().build();
            assertThat(bodies).hasSize(3).allSatisfy(body ->
                    assertThat(mapper.readTree(body).path("text").stringValue()).isEqualTo("수집 복구"));
        } finally {
            server.stop(0);
        }
    }

    private SlackWebhookClient client(final String url) {
        final NotifyProperties properties = new NotifyProperties(3, Duration.ofHours(2),
                new NotifyProperties.Slack(url, Duration.ofSeconds(2)));
        return new SlackWebhookClient(WebClient.builder(), properties);
    }

    private void respond(final HttpExchange exchange, final ConcurrentLinkedQueue<String> bodies,
                         final int status, final String body) throws IOException {
        try (exchange) {
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            final byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }
}

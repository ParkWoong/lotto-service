package com.lotto.common.service;

import com.lotto.common.collector.CollectorHttpClient;
import com.lotto.common.collector.DrawInput;
import com.lotto.common.config.PropertiesConfig;
import com.lotto.common.exception.LottoException;
import com.lotto.common.properties.CollectorProperties;
import com.lotto.common.properties.CollectorProperties.JapanGame;
import com.lotto.japan.collector.ChaosWorldClient;
import com.lotto.japan.collector.ChaosWorldParser;
import com.lotto.usa.collector.NyOpenDataClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.reactive.function.client.WebClient;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.json.JsonMapper;

class CollectorSourcesTest {

    private static final Charset SHIFT_JIS = Charset.forName("Shift_JIS");
    private static final Clock CLOCK = GameFixtures.clockAt("2026-12-06T00:00:00Z");

    private HttpServer server;
    private ApplicationContextRunner contextRunner;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        final String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
        contextRunner = new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(PropertiesConfig.class)
                .withPropertyValues(
                        "lotto.collector.japan.base-url=" + baseUrl,
                        "lotto.collector.usa.base-url=" + baseUrl);
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void readsBothJapaneseSamplesAndLimitsRequestsPerGame() {
        final Queue<String> requests = new ConcurrentLinkedQueue<>();
        server.createContext("/", exchange -> {
            final String path = exchange.getRequestURI().getPath();
            requests.add(path);
            respond(exchange, 200, sample(path.substring(1)));
        });
        server.start();

        contextRunner.run(context -> {
            final CollectorProperties settings = context.getBean(CollectorProperties.class);
            final ChaosWorldClient client = new ChaosWorldClient(http(settings),
                    new ChaosWorldParser(GameFixtures.rules(CLOCK)), settings);

            final List<DrawInput> loto6 = client.fetch("loto6").orElseThrow();
            assertThat(loto6).extracting(DrawInput::drawNo).containsExactly(1, 2, 3);
            assertThat(loto6.get(0)).isEqualTo(new DrawInput("loto6", LocalDate.parse("2000-10-05"), 1,
                    List.of(2, 8, 10, 13, 27, 30), List.of(39)));

            final List<DrawInput> loto7 = client.fetch("loto7").orElseThrow();
            assertThat(loto7).extracting(DrawInput::drawNo).containsExactly(1, 2, 3);
            assertThat(loto7.get(0)).isEqualTo(new DrawInput("loto7", LocalDate.parse("2013-04-05"), 1,
                    List.of(7, 10, 12, 17, 23, 28, 34), List.of(3, 15)));

            assertThat(requests).containsExactly("/data_basic.js", "/data_prize.js", "/data7_basic.js", "/data7_prize.js");
        });
    }

    @Test
    void rejectsInvalidJapaneseColumnsRoundContinuityAndNumberRange() throws IOException {
        final ChaosWorldParser parser = new ChaosWorldParser(GameFixtures.rules(CLOCK));
        final JapanGame game = new JapanGame("data_basic.js", "data_prize.js", 5);
        final String numbers = new String(sample(game.numbersFile()), SHIFT_JIS);
        final String dates = new String(sample(game.datesFile()), SHIFT_JIS);

        assertThatIllegalArgumentException().isThrownBy(() -> parser.parse("loto6", game, numbers,
                dates.replace("45513600,40961900,", "45513600,")));
        assertThatIllegalArgumentException().isThrownBy(() -> parser.parse("loto6", game,
                numbers.replace("27,30,39,", "27,39,"), dates));
        assertThatIllegalArgumentException().isThrownBy(() -> parser.parse("loto6", game,
                numbers.replace("2,1,9,16,20,21,43,5", "3,1,9,16,20,21,43,5"), dates));
        assertThatIllegalArgumentException().isThrownBy(() -> parser.parse("loto6", game,
                numbers.replace("27,30,39,", "27,44,39,"), dates));
    }

    @Test
    void readsBothUsSamplesAcrossPages() {
        final Queue<String> queries = new ConcurrentLinkedQueue<>();
        server.createContext("/", exchange -> {
            final String query = exchange.getRequestURI().getQuery();
            queries.add(query);
            final byte[] body = query.contains("$offset=0") ? sample(exchange.getRequestURI().getPath().substring(1))
                    : "[]".getBytes(StandardCharsets.UTF_8);
            respond(exchange, 200, body);
        });
        server.start();

        contextRunner.withPropertyValues("lotto.collector.usa.page-size=3").run(context -> {
            final NyOpenDataClient client = nyClient(context.getBean(CollectorProperties.class));

            final List<DrawInput> powerball = client.fetch("powerball").orElseThrow();
            assertThat(powerball).hasSize(3);
            assertThat(powerball.get(0)).isEqualTo(new DrawInput("powerball", LocalDate.parse("2010-02-03"), null,
                    List.of(17, 22, 36, 37, 52), List.of(24)));

            final List<DrawInput> megaMillions = client.fetch("megamillions").orElseThrow();
            assertThat(megaMillions).hasSize(3);
            assertThat(megaMillions.get(0)).isEqualTo(new DrawInput("megamillions", LocalDate.parse("2002-05-17"), null,
                    List.of(15, 18, 25, 33, 47), List.of(30)));
            assertThat(queries).containsExactly(
                    "$limit=3&$order=draw_date&$offset=0", "$limit=3&$order=draw_date&$offset=3",
                    "$limit=3&$order=draw_date&$offset=0", "$limit=3&$order=draw_date&$offset=3");
        });
    }

    @Test
    void converts403ToSafeFailureAnd404ToNoData() {
        server.createContext("/d6yy-54nr.json",
                exchange -> respond(exchange, 403, "upstream details".getBytes(StandardCharsets.UTF_8)));
        server.createContext("/5xaw-6ayf.json", exchange -> respond(exchange, 404, new byte[0]));
        server.start();

        contextRunner.run(context -> {
            final NyOpenDataClient client = nyClient(context.getBean(CollectorProperties.class));
            assertThatThrownBy(() -> client.fetch("powerball"))
                    .isInstanceOfSatisfying(LottoException.class, failure -> {
                        assertThat(failure.getMessageKey()).isEqualTo("collect.error.http");
                        assertThat(failure.getMessageArguments()).containsExactly(403);
                    });
            assertThat(client.fetch("megamillions").orElseThrow()).isEmpty();
        });
    }

    @Test
    void missingPageDiscardsRowsFromEarlierPages() {
        server.createContext("/d6yy-54nr.json", exchange -> {
            if (exchange.getRequestURI().getQuery().contains("$offset=0")) {
                respond(exchange, 200, sample("d6yy-54nr.json"));
            } else {
                respond(exchange, 404, new byte[0]);
            }
        });
        server.start();

        contextRunner.withPropertyValues("lotto.collector.usa.page-size=3").run(context -> {
            final NyOpenDataClient client = nyClient(context.getBean(CollectorProperties.class));
            assertThat(client.fetch("powerball").orElseThrow()).isEmpty();
        });
    }

    @Test
    void timesOutWhileWaitingForTheSource() {
        final CountDownLatch releaseResponse = new CountDownLatch(1);
        server.createContext("/", exchange -> {
            try {
                releaseResponse.await(5, TimeUnit.SECONDS);
                respond(exchange, 200, "[]".getBytes(StandardCharsets.UTF_8));
            } catch (final InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                exchange.close();
            }
        });
        server.start();

        try {
            contextRunner.withPropertyValues("lotto.collector.timeout=200ms").run(context -> {
                final NyOpenDataClient client = nyClient(context.getBean(CollectorProperties.class));
                assertThatThrownBy(() -> client.fetch("powerball"))
                        .isInstanceOfSatisfying(LottoException.class,
                                failure -> assertThat(failure.getMessageKey()).isEqualTo("collect.error.timeout"));
            });
        } finally {
            releaseResponse.countDown();
        }
    }

    private static CollectorHttpClient http(final CollectorProperties properties) {
        return new CollectorHttpClient(WebClient.builder(), properties);
    }

    private static NyOpenDataClient nyClient(final CollectorProperties properties) {
        return new NyOpenDataClient(http(properties), properties, JsonMapper.builder().build());
    }

    private static byte[] sample(final String name) throws IOException {
        return new ClassPathResource("collector/" + name).getContentAsByteArray();
    }

    private static void respond(final HttpExchange exchange, final int status, final byte[] body) throws IOException {
        try (exchange) {
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                exchange.getResponseBody().write(body);
            }
        }
    }
}

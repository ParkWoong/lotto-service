package com.lotto.common.service;

import com.lotto.australia.collector.LotterywestClient;
import com.lotto.common.collector.CollectorHttpClient;
import com.lotto.common.collector.DrawInput;
import com.lotto.common.config.PropertiesConfig;
import com.lotto.common.entity.Draw;
import com.lotto.common.exception.LottoException;
import com.lotto.common.properties.CollectorProperties;
import com.lotto.common.properties.CollectorProperties.JapanGame;
import com.lotto.common.repository.DrawRepository;
import com.lotto.japan.collector.ChaosWorldClient;
import com.lotto.japan.collector.ChaosWorldParser;
import com.lotto.korea.collector.DhLotteryClient;
import com.lotto.usa.collector.NyOpenDataClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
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
    private static final String KOREA_GAME = "lotto645";
    private static final String EMPTY_KOREA_PAGE = "{\"data\":{\"list\":[]}}";
    private static final String AUSTRALIA_PATH = "/api/games";
    private static final String AUSTRALIA_POWERBALL = "powerballau";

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
                        "lotto.collector.usa.base-url=" + baseUrl,
                        "lotto.collector.korea.base-url=" + baseUrl,
                        "lotto.collector.australia.base-url=" + baseUrl,
                        "lotto.collector.korea.page-interval=1ms");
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

    @Test
    void koreaBackfillsFromCenterThenAdvancesUntilEmptyPage() throws IOException {
        final String sample = koreaSample();
        final String firstPage = sample.replace("1204", "2").replace("1203", "1")
                .replace("20251227", "20021214").replace("20251220", "20021207");
        final String nextPage = sample.replace("1204", "4").replace("1203", "3")
                .replace("20251227", "20021228").replace("20251220", "20021221");
        final Queue<String> requests = koreaPages(firstPage, nextPage, EMPTY_KOREA_PAGE);

        contextRunner.run(context -> {
            final DhLotteryClient client = koreaClient(context.getBean(CollectorProperties.class), null);
            assertThat(client.fetch(KOREA_GAME).orElseThrow()).extracting(DrawInput::drawNo)
                    .containsExactly(1, 2, 3, 4);
            assertThat(requests).containsExactly(
                    "/lt645/selectPstLt645InfoNew.do?srchDir=center&srchLtEpsd=1",
                    "/lt645/selectPstLt645InfoNew.do?srchDir=latest&srchCursorLtEpsd=2",
                    "/lt645/selectPstLt645InfoNew.do?srchDir=latest&srchCursorLtEpsd=4");
        });
    }

    @Test
    void koreaMapsSampleFiltersStoredRoundsAndStopsAtPageLimit() throws IOException {
        final Queue<String> requests = koreaPages(koreaSample(), EMPTY_KOREA_PAGE);
        contextRunner.withPropertyValues("lotto.collector.korea.max-pages=1").run(context -> {
            final DhLotteryClient client = koreaClient(context.getBean(CollectorProperties.class), 1203);
            assertThat(client.fetch(KOREA_GAME).orElseThrow()).containsExactly(
                    new DrawInput(KOREA_GAME, LocalDate.of(2025, 12, 27), 1204,
                            List.of(8, 16, 28, 30, 31, 44), List.of(27)));
            assertThat(requests).containsExactly(
                    "/lt645/selectPstLt645InfoNew.do?srchDir=latest&srchCursorLtEpsd=1203");
        });
    }

    @Test
    void koreaUsesCenterWhenOnlyTheFirstRoundIsStored() throws IOException {
        final String firstPage = koreaSample().replace("1204", "2").replace("1203", "1");
        final Queue<String> requests = koreaPages(firstPage, EMPTY_KOREA_PAGE);
        contextRunner.run(context -> {
            final DhLotteryClient client = koreaClient(context.getBean(CollectorProperties.class), 1);
            assertThat(client.fetch(KOREA_GAME).orElseThrow()).extracting(DrawInput::drawNo).containsExactly(2);
            assertThat(requests).containsExactly(
                    "/lt645/selectPstLt645InfoNew.do?srchDir=center&srchLtEpsd=1",
                    "/lt645/selectPstLt645InfoNew.do?srchDir=latest&srchCursorLtEpsd=2");
        });
    }

    @Test
    void koreaRejectsMissingNumberAndInvalidDates() throws IOException {
        final String sample = koreaSample();
        koreaPages(sample.replace("\"bnsWnNo\": 27", "\"unexpected\": 27"),
                sample.replace("20251227", "2025-12-27"), sample.replace("20251227", "20250230"));

        contextRunner.run(context -> {
            final DhLotteryClient client = koreaClient(context.getBean(CollectorProperties.class), 1202);
            for (int attempt = 0; attempt < 3; attempt++) {
                assertThatIllegalArgumentException().isThrownBy(() -> client.fetch(KOREA_GAME));
            }
        });
    }

    @Test
    void koreaReportsForbiddenAndTimeout() {
        final CountDownLatch releaseResponse = new CountDownLatch(1);
        server.createContext("/", exchange -> {
            if (exchange.getRequestURI().getQuery().endsWith("=1202")) {
                respond(exchange, 403, new byte[0]);
                return;
            }
            try {
                releaseResponse.await(5, TimeUnit.SECONDS);
            } catch (final InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        server.start();

        try {
            contextRunner.run(context -> {
                final DhLotteryClient client = koreaClient(context.getBean(CollectorProperties.class), 1202);
                assertThatThrownBy(() -> client.fetch(KOREA_GAME))
                        .isInstanceOfSatisfying(LottoException.class, failure -> {
                            assertThat(failure.getMessageKey()).isEqualTo("collect.error.http");
                            assertThat(failure.getMessageArguments()).containsExactly(403);
                        });
            });
            contextRunner.withPropertyValues("lotto.collector.timeout=200ms").run(context -> {
                final DhLotteryClient client = koreaClient(context.getBean(CollectorProperties.class), 1203);
                assertThatThrownBy(() -> client.fetch(KOREA_GAME))
                        .isInstanceOfSatisfying(LottoException.class,
                                failure -> assertThat(failure.getMessageKey()).isEqualTo("collect.error.timeout"));
            });
        } finally {
            releaseResponse.countDown();
        }
    }

    @Test
    void lotterywestMapsFiveGamesInOneRequestAndFiltersStoredDraws() throws IOException {
        final byte[] body = sample("lotterywest.json");
        final Queue<String> requests = new ConcurrentLinkedQueue<>();
        server.createContext(AUSTRALIA_PATH, exchange -> {
            requests.add(exchange.getRequestURI().toString());
            respond(exchange, 200, body);
        });
        server.start();

        contextRunner.run(context -> {
            final CollectorProperties settings = context.getBean(CollectorProperties.class);
            final DrawRepository draws = mock(DrawRepository.class);
            final LotterywestClient client = new LotterywestClient(http(settings), settings, draws, JsonMapper.builder().build());
            final var run = client.startRun();

            assertThat(run.apply("saturdaylotto").orElseThrow()).extracting(DrawInput::drawNo)
                    .containsExactly(4733, 4735);
            assertThat(run.apply("ozlotto").orElseThrow()).extracting(DrawInput::drawNo).containsExactly(1710, 1711);
            assertThat(run.apply(AUSTRALIA_POWERBALL).orElseThrow()).extracting(DrawInput::drawNo)
                    .containsExactly(1593, 1594);
            assertThat(run.apply("setforlife").orElseThrow()).extracting(DrawInput::drawNo).containsExactly(4139, 4140);
            assertThat(run.apply("weekdaywindfall").orElseThrow()).extracting(DrawInput::drawNo)
                    .containsExactly(4790, 4791);
            assertThat(requests).containsExactly(AUSTRALIA_PATH);

            when(draws.findFirstByGameAndDrawNoIsNotNullOrderByDrawNoDesc(AUSTRALIA_POWERBALL))
                    .thenReturn(Optional.of(Draw.builder().drawNo(1593).build()));
            assertThat(client.fetch(AUSTRALIA_POWERBALL).orElseThrow()).containsExactly(
                    new DrawInput(AUSTRALIA_POWERBALL, LocalDate.of(2026, 12, 3), 1594,
                            List.of(8, 1, 2, 21, 5, 33, 10), List.of(15)));
            assertThat(requests).containsExactly(AUSTRALIA_PATH, AUSTRALIA_PATH);
        });
    }

    @Test
    void lotterywestOrdersKeysNumericallyAndRejectsInvalidPayloads() throws IOException {
        final String body = new String(sample("lotterywest.json"), StandardCharsets.UTF_8);
        final String extra = "\"supplementary_numbers\": {\"1\": \"15\"}";
        final Queue<String> responses = new ConcurrentLinkedQueue<>(List.of(
                body.replace(extra, """
                        "supplementary_numbers": {"10":"20","11":"19","2":"1","1":"3","3":"4",
                        "4":"5","5":"6","6":"7","7":"8","8":"9","9":"10"}"""),
                body.replace("\"1\": \"15\"", "\"1\": \"NaN\""),
                body.replace(extra, "\"unexpected\": {}"),
                body.replace("2026-12-03", "20261203"),
                body.replace("2026-12-03", "2026-11-31"),
                body.replace("\"5132\":", "\"missing\":")));
        server.createContext(AUSTRALIA_PATH, exchange ->
                respond(exchange, 200, responses.remove().getBytes(StandardCharsets.UTF_8)));
        server.start();

        contextRunner.run(context -> {
            final CollectorProperties settings = context.getBean(CollectorProperties.class);
            final LotterywestClient client = new LotterywestClient(
                    http(settings), settings, mock(DrawRepository.class), JsonMapper.builder().build());
            assertThat(client.fetch(AUSTRALIA_POWERBALL).orElseThrow().get(1).extra())
                    .containsExactly(3, 1, 4, 5, 6, 7, 8, 9, 10, 20, 19);
            for (int invalid = 0; invalid < 5; invalid++) {
                assertThatIllegalArgumentException().isThrownBy(() -> client.fetch(AUSTRALIA_POWERBALL));
            }
        });
    }

    @Test
    void lotterywestReports403AndTimeout() {
        final Queue<Integer> requests = new ConcurrentLinkedQueue<>();
        final CountDownLatch releaseResponse = new CountDownLatch(1);
        server.createContext(AUSTRALIA_PATH, exchange -> {
            requests.add(1);
            if (requests.size() == 1) {
                respond(exchange, 403, new byte[0]);
                return;
            }
            try {
                releaseResponse.await(5, TimeUnit.SECONDS);
            } catch (final InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        server.start();

        try {
            contextRunner.run(context -> {
                final CollectorProperties settings = context.getBean(CollectorProperties.class);
                final LotterywestClient client = new LotterywestClient(
                        http(settings), settings, mock(DrawRepository.class), JsonMapper.builder().build());
                final var run = client.startRun();
                for (final String game : List.of(AUSTRALIA_POWERBALL, "ozlotto")) {
                    assertThatThrownBy(() -> run.apply(game))
                            .isInstanceOfSatisfying(LottoException.class, failure -> {
                                assertThat(failure.getMessageKey()).isEqualTo("collect.error.http");
                                assertThat(failure.getMessageArguments()).containsExactly(403);
                            });
                }
                assertThat(requests).hasSize(1);
            });
            contextRunner.withPropertyValues("lotto.collector.timeout=200ms").run(context -> {
                final CollectorProperties settings = context.getBean(CollectorProperties.class);
                final LotterywestClient client = new LotterywestClient(
                        http(settings), settings, mock(DrawRepository.class), JsonMapper.builder().build());
                assertThatThrownBy(() -> client.fetch(AUSTRALIA_POWERBALL))
                        .isInstanceOfSatisfying(LottoException.class,
                                failure -> assertThat(failure.getMessageKey()).isEqualTo("collect.error.timeout"));
            });
        } finally {
            releaseResponse.countDown();
        }
    }

    private Queue<String> koreaPages(final String... pages) {
        final Queue<String> requests = new ConcurrentLinkedQueue<>();
        final Queue<String> responses = new ConcurrentLinkedQueue<>(List.of(pages));
        server.createContext("/", exchange -> {
            requests.add(exchange.getRequestURI().toString());
            final String next = responses.poll();
            respond(exchange, 200, (next == null ? EMPTY_KOREA_PAGE : next).getBytes(StandardCharsets.UTF_8));
        });
        server.start();
        return requests;
    }

    private static DhLotteryClient koreaClient(final CollectorProperties properties, final Integer storedMax) {
        final DrawRepository draws = mock(DrawRepository.class);
        when(draws.findFirstByGameAndDrawNoIsNotNullOrderByDrawNoDesc(KOREA_GAME))
                .thenReturn(Optional.ofNullable(storedMax).map(drawNo -> Draw.builder().drawNo(drawNo).build()));
        return new DhLotteryClient(http(properties), properties, draws, JsonMapper.builder().build());
    }

    private static String koreaSample() throws IOException {
        return new String(sample("dhlottery.json"), StandardCharsets.UTF_8);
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

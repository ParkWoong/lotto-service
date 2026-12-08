package com.lotto;

import com.lotto.common.collector.CollectorHttpClient;
import com.lotto.common.collector.DrawCollector.Source;
import com.lotto.common.collector.DrawInput;
import com.lotto.common.config.LottoScheduler;
import com.lotto.common.entity.BanditArm;
import com.lotto.common.entity.CollectStatus;
import com.lotto.common.entity.Draw;
import com.lotto.common.entity.DrawPickStats;
import com.lotto.common.entity.Pick;
import com.lotto.common.entity.Strategy;
import com.lotto.common.notify.BatchAlertService;
import com.lotto.common.notify.SlackWebhookClient;
import com.lotto.common.properties.AiProperties;
import com.lotto.common.properties.GameProperties;
import com.lotto.common.properties.NotifyProperties;
import com.lotto.common.properties.RetentionProperties;
import com.lotto.common.repository.AiStatusRepository;
import com.lotto.common.repository.BanditArmRepository;
import com.lotto.common.repository.BanditStateRepository;
import com.lotto.common.repository.CollectStatusRepository;
import com.lotto.common.repository.DrawPickStatsRepository;
import com.lotto.common.repository.DrawRepository;
import com.lotto.common.repository.PickRepository;
import com.lotto.common.repository.StrategyRepository;
import com.lotto.common.service.BanditService;
import com.lotto.common.service.CollectService;
import com.lotto.common.service.CollectService.Result;
import com.lotto.common.service.DrawScheduleService;
import com.lotto.common.service.GameRuleService;
import com.lotto.common.service.GradeService;
import com.lotto.common.service.LottoBatchService;
import com.lotto.common.service.StatsService;
import com.lotto.common.service.StrategyService;
import com.lotto.usa.collector.NyOpenDataClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.reactive.function.client.WebClient;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "lotto.api.admin-token=test-admin-token",
        "lotto.ai.enabled=false",
        "lotto.collector.japan.base-url=http://127.0.0.1:1/",
        "lotto.collector.korea.base-url=http://127.0.0.1:1/",
        "lotto.collector.australia.base-url=http://127.0.0.1:1/",
        "lotto.collector.korea.page-interval=1ms"
})
class LottoApplicationTest {

    private static final String TOKEN_HEADER = "X-Admin-Token";
    private static final String TOKEN = "test-admin-token";
    private static final String DRAWS_URL = "/api/admin/draws";
    private static final String COLLECT_URL = "/api/admin/collect";
    private static final String STATUS_URL = "/api/admin/collect/status";
    private static final String KOREA_GAME = "lotto645";
    private static final String KOREA_SOURCE_URL = "http://127.0.0.1:1/lt645/selectPstLt645InfoNew.do?";
    private static final String EMPTY_KOREA_PAGE = "{\"data\":{\"list\":[]}}";
    private static final String AUSTRALIA_GAME = "powerballau";
    private static final URI AUSTRALIA_SOURCE_URL = URI.create("http://127.0.0.1:1/api/games");

    @Container
    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    @MockitoBean
    private NyOpenDataClient source;

    @MockitoBean
    private CollectorHttpClient sourceHttp;

    @MockitoBean
    private SlackWebhookClient slack;

    @LocalServerPort
    private int port;

    @Autowired
    private CollectService collector;

    @Autowired
    private DrawRepository draws;

    @Autowired
    private CollectStatusRepository statuses;

    @Autowired
    private PickRepository picks;

    @Autowired
    private DrawPickStatsRepository stats;

    @Autowired
    private StrategyRepository strategies;

    private MockMvc mvc;

    @DynamicPropertySource
    static void datasource(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @BeforeEach
    void prepare(@Autowired final WebApplicationContext context,
                 @Autowired @Qualifier("adminTokenFilter") final FilterRegistrationBean<OncePerRequestFilter> auth) {
        picks.deleteAll();
        stats.deleteAll();
        strategies.deleteAll();
        draws.deleteAll();
        statuses.deleteAll();
        when(source.games()).thenReturn(Set.of("powerball"));
        when(source.source()).thenReturn(Source.NY_OPEN_DATA);
        mvc = webAppContextSetup(context)
                .addFilter(auth.getFilter(), auth.getUrlPatterns().toArray(String[]::new))
                .build();
    }

    @Test
    void startsWithValidatedSchemaAndSeededAiStatus(
            @Autowired final AiStatusRepository aiStatusRepository, @Autowired final WebClient.Builder webClient,
            @Autowired final WebApplicationContext context) {
        assertThat(aiStatusRepository.findAll())
                .singleElement()
                .satisfies(status -> {
                    assertThat(status.getId()).isEqualTo((byte) 1);
                    assertThat(status.getConsecutiveFailures()).isZero();
                    assertThat(status.getUpdatedAt()).isNotNull();
                });
        assertThat(webClient).isNotNull();
        assertThat(context.getBeansOfType(LottoScheduler.class)).isEmpty();
    }

    @Test
    void repeatIsIdempotentAndConflictingBatchDoesNotChangeStoredDraws() {
        final DrawInput original = powerball("2010-02-03", 17);
        when(source.fetch("powerball")).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return Optional.of(List.of(original));
        });

        assertThat(collector.collect("powerball").get(0).result()).isEqualTo(Result.SUCCESS);
        assertThat(collector.collect("powerball").get(0).result()).isEqualTo(Result.NO_NEW);
        assertThat(draws.count()).isEqualTo(1);

        when(source.fetch("powerball")).thenReturn(Optional.of(List.of(
                powerball("2010-02-06", 17), powerball("2010-02-03", 18))));
        assertThat(collector.collect("powerball").get(0).result()).isEqualTo(Result.FAILED);
        assertThat(draws.findAll()).singleElement().satisfies(draw -> {
            assertThat(draw.getDrawDate()).isEqualTo(original.drawDate());
            assertThat(draw.getMainNumbers()).isEqualTo(original.main());
            assertThat(draw.getSource()).isEqualTo("NY_OPEN_DATA");
        });
        final CollectStatus failure = statuses.findById("powerball").orElseThrow();
        assertThat(failure.getConsecutiveFailures()).isEqualTo(1);
        assertThat(failure.getLastFailureAt()).isNotNull();
        assertThat(failure.getLastError()).contains("충돌");
        assertThat(failure.getLastSuccessAt()).isNotNull();

        when(source.fetch("powerball")).thenReturn(Optional.of(List.of(original)));
        assertThat(collector.collect("powerball").get(0).result()).isEqualTo(Result.NO_NEW);
        final CollectStatus recovered = statuses.findById("powerball").orElseThrow();
        assertThat(recovered.getConsecutiveFailures()).isZero();
        assertThat(recovered.getLastError()).isNull();
        assertThat(recovered.getLastFailureAt()).isEqualTo(failure.getLastFailureAt());
    }

    @Test
    void invalidRangeAndDuplicateDatesRejectEntireBatch() {
        final DrawInput valid = powerball("2010-02-03", 17);
        when(source.fetch("powerball")).thenReturn(Optional.of(List.of(valid, powerball("2010-02-06", 60))));
        assertThat(collector.collect("powerball").get(0).result()).isEqualTo(Result.FAILED);
        assertThat(draws.count()).isZero();

        when(source.fetch("powerball")).thenReturn(Optional.of(List.of(valid, valid)));
        assertThat(collector.collect("powerball").get(0).result()).isEqualTo(Result.FAILED);
        assertThat(draws.count()).isZero();
        assertThat(statuses.findById("powerball").orElseThrow().getConsecutiveFailures()).isEqualTo(2);
    }

    @Test
    void koreaBackfillIsIdempotentAndServedOnlyUnderKorea() throws Exception {
        final String page = koreaPage().replace("ltEpsd\": 2", "ltEpsd\": 1").replace("ltEpsd\": 3", "ltEpsd\": 2")
                .replace("20021214", "20021207").replace("20021221", "20021214");
        koreaResponse("srchDir=center&srchLtEpsd=1", page);
        koreaResponse("srchDir=latest&srchCursorLtEpsd=2", EMPTY_KOREA_PAGE);

        assertThat(collector.collect(KOREA_GAME).get(0).result()).isEqualTo(Result.SUCCESS);
        assertThat(collector.collect(KOREA_GAME).get(0).result()).isEqualTo(Result.NO_NEW);
        assertThat(draws.findByGame(KOREA_GAME)).hasSize(2)
                .allSatisfy(draw -> assertThat(draw.getSource()).isEqualTo("DH_LOTTERY"));
        verify(sourceHttp).get(URI.create(KOREA_SOURCE_URL + "srchDir=center&srchLtEpsd=1"));
        verify(sourceHttp, times(2)).get(URI.create(KOREA_SOURCE_URL + "srchDir=latest&srchCursorLtEpsd=2"));

        mvc.perform(get("/api/games"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].game", containsInAnyOrder("loto6", "loto7", "powerball",
                        "megamillions", KOREA_GAME, "saturdaylotto", "ozlotto", AUSTRALIA_GAME,
                        "setforlife", "weekdaywindfall")));
        mvc.perform(get("/api/korea/lotto645/draws/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.drawNo").value(2))
                .andExpect(jsonPath("$.drawDate").value("2002-12-14"));
        mvc.perform(get("/api/japan/lotto645/draws/latest"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void koreaRejectsAnIncrementalGapWithoutStoringTheValidPrefix() throws IOException {
        final String page = koreaPage();
        collector.enter(new DrawInput(KOREA_GAME, LocalDate.of(2002, 12, 7), 1,
                List.of(1, 2, 3, 4, 5, 6), List.of(7)));
        koreaResponse("srchDir=center&srchLtEpsd=1", page.replace("ltEpsd\": 3", "ltEpsd\": 4"));
        koreaResponse("srchDir=latest&srchCursorLtEpsd=4", EMPTY_KOREA_PAGE);

        assertThat(collector.collect(KOREA_GAME).get(0).result()).isEqualTo(Result.FAILED);
        assertThat(draws.findByGame(KOREA_GAME)).extracting(Draw::getDrawNo).containsExactly(1);
        assertThat(statuses.findById(KOREA_GAME).orElseThrow().getConsecutiveFailures()).isEqualTo(1);

        koreaResponse("srchDir=center&srchLtEpsd=1", page);
        koreaResponse("srchDir=latest&srchCursorLtEpsd=3", EMPTY_KOREA_PAGE);
        assertThat(collector.collect(KOREA_GAME).get(0).result()).isEqualTo(Result.SUCCESS);
        assertThat(draws.findByGame(KOREA_GAME)).extracting(Draw::getDrawNo).containsExactlyInAnyOrder(1, 2, 3);
    }

    @Test
    void australiaCollectsTenPerConsecutiveGameAndSharesTheResponseAcrossTheRun() throws Exception {
        when(sourceHttp.get(AUSTRALIA_SOURCE_URL)).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return Optional.of(australiaPage().getBytes(StandardCharsets.UTF_8));
        });
        when(source.startRun()).thenCallRealMethod();
        when(source.fetch("powerball")).thenReturn(Optional.of(List.of(powerball("2010-02-03", 17))));
        final Set<String> consecutiveGames =
                Set.of("saturdaylotto", "ozlotto", AUSTRALIA_GAME, "setforlife", "weekdaywindfall");

        final var first = collector.collect(null);
        assertThat(first.stream().filter(result -> consecutiveGames.contains(result.game())))
                .hasSize(5)
                .allSatisfy(result -> {
                    assertThat(result.result()).isEqualTo(Result.SUCCESS);
                    assertThat(result.inserted()).isEqualTo(10);
                });
        verify(sourceHttp).get(AUSTRALIA_SOURCE_URL);

        final var second = collector.collect(null);
        assertThat(second.stream().filter(result -> consecutiveGames.contains(result.game())))
                .hasSize(5)
                .allSatisfy(result -> assertThat(result.result()).isEqualTo(Result.NO_NEW));
        for (final String game : consecutiveGames) {
            assertThat(draws.findByGame(game)).hasSize(10)
                    .allSatisfy(draw -> assertThat(draw.getSource()).isEqualTo("LOTTERYWEST"));
        }
        verify(sourceHttp, times(2)).get(AUSTRALIA_SOURCE_URL);

        mvc.perform(get("/api/games"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.country == 'australia')].game", containsInAnyOrder(
                        "saturdaylotto", "ozlotto", AUSTRALIA_GAME, "setforlife", "weekdaywindfall")));
        mvc.perform(get("/api/australia/powerballau/draws/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.drawNo").value(1594))
                .andExpect(jsonPath("$.drawDate").value("2026-12-03"));
        mvc.perform(get("/api/usa/powerballau/draws/latest"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(get("/api/usa/powerball/draws/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.drawDate").value("2010-02-03"));
    }

    @Test
    void australiaRejectsAnInternalGapWithoutStoringAnyRows() throws IOException {
        final String body = australiaPage().lines()
                .filter(line -> !line.contains("\"draw_num\": 1593"))
                .collect(Collectors.joining("\n"));
        when(sourceHttp.get(AUSTRALIA_SOURCE_URL)).thenReturn(Optional.of(body.getBytes(StandardCharsets.UTF_8)));

        assertThat(collector.collect(AUSTRALIA_GAME).get(0).result()).isEqualTo(Result.FAILED);
        assertThat(draws.findByGame(AUSTRALIA_GAME)).isEmpty();
        assertThat(statuses.findById(AUSTRALIA_GAME).orElseThrow().getConsecutiveFailures()).isEqualTo(1);
    }

    @Test
    void australiaStoresTheAvailableWindowAndWarnsAboutMissingOlderDraws(final CapturedOutput output) throws IOException {
        collector.enter(new DrawInput(AUSTRALIA_GAME, LocalDate.of(2026, 9, 3), 1570,
                List.of(1, 2, 3, 4, 5, 6, 7), List.of(8)));
        when(sourceHttp.get(AUSTRALIA_SOURCE_URL))
                .thenReturn(Optional.of(australiaPage().getBytes(StandardCharsets.UTF_8)));

        final var result = collector.collect(AUSTRALIA_GAME).get(0);
        assertThat(result.result()).isEqualTo(Result.SUCCESS);
        assertThat(result.inserted()).isEqualTo(10);
        assertThat(draws.findByGame(AUSTRALIA_GAME)).hasSize(11);
        assertThat(output.getOut()).contains("[COLLECT] 수집 원본 범위 밖 누락 회차",
                "game    : powerballau", "missing : 1571~1584");
    }

    @Test
    void japanIntervalUsesPersistedAttemptsAndKeepsFailureStatus() {
        final CollectStatus previous = new CollectStatus("loto6");
        previous.recordFailure(LocalDateTime.now(ZoneOffset.UTC), "이전 요청 실패");
        statuses.save(previous);

        assertThat(collector.collect("loto6").get(0).result()).isEqualTo(Result.NO_NEW);
        final CollectStatus current = statuses.findById("loto6").orElseThrow();
        assertThat(current.getConsecutiveFailures()).isEqualTo(1);
        assertThat(current.getLastSuccessAt()).isNull();
        assertThat(current.getLastError()).isEqualTo(previous.getLastError());
    }

    @Test
    void storesUtcTimestampsWithoutTimeZoneShift(@Autowired final JdbcTemplate jdbc) {
        final CollectStatus status = new CollectStatus("loto7");
        status.recordSuccess(LocalDateTime.now(ZoneOffset.UTC));
        statuses.save(status);

        final Long secondsFromUtcNow = jdbc.queryForObject(
                "select abs(timestampdiff(second, last_success_at, utc_timestamp(3))) from collect_status where game = ?",
                Long.class, "loto7");
        assertThat(secondsFromUtcNow).isLessThan(60);
    }

    @Test
    void adminEndpointsRequireAuthentication() throws Exception {
        mvc.perform(post(COLLECT_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(post(DRAWS_URL))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/batch"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(STATUS_URL).header(TOKEN_HEADER, "invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/unknown"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void manualEntryCreatesSkipsRejectsConflictsAndValidatesRange() throws Exception {
        final String original = """
                {"game":"loto6","drawDate":"2000-10-05","drawNo":1,"main":[30,27,13,10,8,2],"extra":[39]}
                """;
        mvc.perform(post(DRAWS_URL).header(TOKEN_HEADER, TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content(original))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.main[0]").value(2))
                .andExpect(jsonPath("$.source").value("ADMIN"));
        mvc.perform(post(DRAWS_URL).header(TOKEN_HEADER, TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content(original.replace("[30,27,13,10,8,2]", "[2,8,10,13,27,30]")))
                .andExpect(status().isOk());
        mvc.perform(post(DRAWS_URL).header(TOKEN_HEADER, TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content(original.replace("[39]", "[40]")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
        mvc.perform(post(DRAWS_URL).header(TOKEN_HEADER, TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content(original.replace("2000-10-05", "2000-10-12")))
                .andExpect(status().isConflict());
        mvc.perform(post(DRAWS_URL).header(TOKEN_HEADER, TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content(original.replace("[39]", "[44]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(post(DRAWS_URL).header(TOKEN_HEADER, TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content(original.replace("[39]", "[39.5]")))
                .andExpect(status().isBadRequest());
        assertThat(draws.count()).isEqualTo(1);
    }

    @Test
    void adminCollectReturnsResultsAndStatusIncludesSeededAiAndLatestDraw() throws Exception {
        when(source.fetch("powerball")).thenReturn(Optional.of(List.of(powerball("2010-02-03", 17))));
        mvc.perform(post(COLLECT_URL).header(TOKEN_HEADER, TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"game":"powerball"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].result").value("SUCCESS"))
                .andExpect(jsonPath("$[0].latestDrawDate").value("2010-02-03"));
        mvc.perform(post(COLLECT_URL).header(TOKEN_HEADER, TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"game":"unknown"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(get(STATUS_URL).header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.games.length()").value(10))
                .andExpect(jsonPath("$.games[5].game").value("powerball"))
                .andExpect(jsonPath("$.games[5].latestDrawDate").value("2010-02-03"))
                .andExpect(jsonPath("$.games[5].lastSuccessAt").isString())
                .andExpect(jsonPath("$.ai.consecutiveFailures").value(0));
    }

    @Test
    void gradesAggregatesScoresAndCleansUpWithoutLosingStats(
            @Autowired final StatsService service, @Autowired final GradeService gradeService,
            @Autowired final GameRuleService rules, @Autowired final RetentionProperties retention,
            @Autowired final TransactionTemplate transaction) {
        final String game = "powerball";
        final LocalDate date = LocalDate.parse("2025-12-06");
        final LocalDate pendingDate = date.plusDays(2);
        final Clock base = Clock.fixed(date.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        final LocalDateTime created = LocalDateTime.ofInstant(base.instant(), ZoneOffset.UTC);
        final List<Integer> winning = List.of(1, 2, 3, 4, 5);
        final List<Integer> losing = List.of(6, 7, 8, 9, 10);
        draws.save(Draw.builder().game(game).drawDate(date).source("ADMIN")
                .mainNumbers(winning).extraNumbers(List.of(11)).createdAt(created).build());
        final Draw oldEra = draws.save(Draw.builder().game(game).drawDate(LocalDate.parse("2010-02-03"))
                .source("ADMIN").mainNumbers(winning).extraNumbers(List.of(11)).createdAt(created).build());
        final Strategy strategy = strategies.save(Strategy.builder().game(game).drawDate(date)
                .coldWeight(new BigDecimal("0.500")).hotWeight(new BigDecimal("0.500")).recentWindow((short) 10)
                .model("test-model").createdAt(created).build());
        picks.saveAll(List.of(
                pick(game, date, "RANDOM", null, winning, 11, created),
                pick(game, date, "RANDOM", null, List.of(1, 6, 7, 8, 9), 12, created.plusDays(1)),
                pick(game, date, "SEEDED", null, losing, 12, created),
                pick(game, date, "WEIGHTED_AI", strategy.getId(), winning, 11, created),
                pick(game, date, "WEIGHTED_AI", strategy.getId(), List.of(1, 2, 6, 7, 8), 11, created),
                pick(game, date, "WEIGHTED_AI", strategy.getId(), losing, 12, created),
                pick(game, date, "WEIGHTED_AI", strategy.getId(), losing, 12, created),
                pick(game, date, "WEIGHTED_AI", strategy.getId(), losing, 12, created),
                pick(game, pendingDate, "RANDOM", null, losing, 12, created)));

        service.gradePending();
        final Draw graded = draws.findByGameAndDrawDate(game, date).orElseThrow();
        assertThat(graded.getGradedAt()).isNotNull();
        assertThat(draws.findById(oldEra.getId()).orElseThrow().getGradedAt()).isNotNull();
        assertThat(stats.findByGameAndDrawDate(game, oldEra.getDrawDate())).isEmpty();
        final List<DrawPickStats> aggregates = stats.findByGameAndDrawDate(game, date);
        assertThat(aggregates)
                .extracting(DrawPickStats::getAlgorithm, DrawPickStats::getPrizeRank, DrawPickStats::getPickCount,
                        DrawPickStats::getMatchedMainSum, DrawPickStats::getMatchedExtraSum)
                .containsExactlyInAnyOrder(
                        tuple("RANDOM", (byte) 0, 1, 1, 0), tuple("RANDOM", (byte) 1, 1, 5, 1),
                        tuple("SEEDED", (byte) 0, 1, 0, 0),
                        tuple("WEIGHTED_AI", (byte) 0, 3, 0, 0), tuple("WEIGHTED_AI", (byte) 1, 1, 5, 1),
                        tuple("WEIGHTED_AI", (byte) 7, 1, 2, 1));
        assertThat(picks.findByGameAndDrawDate(game, date)).hasSize(8)
                .allSatisfy(pick -> assertThat(pick.getPrizeRank()).isNotNull());
        final Strategy scored = strategies.findById(strategy.getId()).orElseThrow();
        assertThat(scored.getScoreAvgMain()).isEqualByComparingTo("1.400");
        assertThat(scored.getScoreAvgExtra()).isEqualByComparingTo("0.400");
        assertThat(scored.getScoreBestRank()).isEqualTo((byte) 1);
        assertThat(scored.getScoredAt()).isNotNull();

        final Clock later = Clock.offset(base, Duration.ofDays(22));
        final StatsService cleanup = new StatsService(draws, picks, stats, strategies, gradeService, rules,
                retention, transaction, later);
        assertThat(transaction.execute(status -> cleanup.cleanup()).intValue()).isEqualTo(2);
        assertThat(picks.findByGameAndDrawDate(game, date)).hasSize(6)
                .filteredOn(Pick::getAlgorithm, "WEIGHTED_AI").hasSize(5);
        assertThat(picks.findByGameAndDrawDate(game, date)).filteredOn(Pick::getAlgorithm, "RANDOM")
                .singleElement().satisfies(pick -> assertThat(pick.getCreatedAt()).isEqualTo(created.plusDays(1)));
        assertThat(picks.findByGameAndDrawDate(game, pendingDate))
                .singleElement().satisfies(pick -> assertThat(pick.getPrizeRank()).isNull());

        service.gradePending();
        assertThat(draws.findById(graded.getId()).orElseThrow().getGradedAt()).isEqualTo(graded.getGradedAt());
        assertThat(strategies.findById(strategy.getId()).orElseThrow().getScoredAt()).isEqualTo(scored.getScoredAt());
        assertThat(stats.findByGameAndDrawDate(game, date)).extracting(DrawPickStats::getId)
                .containsExactlyInAnyOrderElementsOf(aggregates.stream().map(DrawPickStats::getId).toList());
    }

    @Test
    void savesFiveLinkedAiSetsAndReusesThem(@Autowired final StrategyService service) {
        final Strategy first = service.prepareNext("loto6");
        final Strategy repeat = service.prepareNext("loto6");

        assertThat(first.isFallback()).isTrue();
        assertThat(first.getFallbackReason()).isEqualTo("DISABLED");
        assertThat(repeat.getId()).isEqualTo(first.getId());
        assertThat(picks.findByGameAndDrawDate(first.getGame(), first.getDrawDate())).hasSize(5)
                .allSatisfy(pick -> {
                    assertThat(pick.getAlgorithm()).isEqualTo("WEIGHTED_AI");
                    assertThat(pick.getStrategyId()).isEqualTo(first.getId());
                    assertThat(pick.getMainNumbers()).hasSize(6).doesNotHaveDuplicates();
                    assertThat(pick.getExtraNumbers()).isEmpty();
                });
    }

    @Test
    void batchGradesAndReplaysOnlyNewDraws(
            @Autowired final StatsService grading, @Autowired final StrategyService recommendations,
            @Autowired final BanditService bandit, @Autowired final BanditArmRepository arms,
            @Autowired final BanditStateRepository states, @Autowired final AiProperties ai,
            @Autowired final GameProperties games) throws Exception {
        final Clock clock = Clock.systemUTC();
        final String game = "loto6";
        final LocalDate firstDate = LocalDate.parse("2000-10-05");
        final LocalDate secondDate = firstDate.plusWeeks(1);
        final LocalDateTime created = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        final LottoBatchService batch = new LottoBatchService(mock(CollectService.class), grading, recommendations,
                bandit, games, mock(BatchAlertService.class), Runnable::run);
        try {
            draws.save(Draw.builder().game(game).drawDate(firstDate).source("ADMIN")
                    .mainNumbers(List.of(1, 2, 3, 4, 5, 6)).extraNumbers(List.of(7)).createdAt(created).build());

            batch.runOnce();

            assertThat(draws.findByGameAndDrawDate(game, firstDate).orElseThrow().getGradedAt()).isNotNull();
            assertThat(states.findById(game).orElseThrow().getLastDrawDate()).isEqualTo(firstDate);
            final List<BanditArm> first = arms.findByGameOrderByColdWeightAscHotWeightAscRecentWindowAsc(game);
            final long trialsPerDraw = 6L * ai.bandit().setsPerDraw();
            assertThat(first).hasSize(125).allSatisfy(arm -> assertThat(arm.trials()).isEqualTo(trialsPerDraw));
            final Strategy strategy = strategies.findByGameAndDrawDate(game, new DrawScheduleService(
                    new GameRuleService(games, clock), clock).nextDrawDate(game)).orElseThrow();
            assertThat(strategy.getReason()).contains("1회 재생");
            assertThat(strategy.getReplayDraws()).isEqualTo(1);
            assertThat(first).anySatisfy(arm -> assertThat(strategy.getArmHitRate()).isEqualByComparingTo(
                    BigDecimal.valueOf(arm.hitRate()).setScale(6, RoundingMode.HALF_UP)));
            assertThat(strategy.getRandomHitRate()).isEqualByComparingTo("0.139535");
            mvc.perform(get("/api/japan/loto6/recommendations"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.strategy.replayDraws").value(1))
                    .andExpect(jsonPath("$.strategy.armHitRate").value(strategy.getArmHitRate().doubleValue()))
                    .andExpect(jsonPath("$.strategy.randomHitRate").value(0.139535));

            draws.save(Draw.builder().game(game).drawDate(secondDate).source("ADMIN")
                    .mainNumbers(List.of(7, 8, 9, 10, 11, 12)).extraNumbers(List.of(13)).createdAt(created).build());

            batch.runOnce();

            assertThat(states.findById(game).orElseThrow().getLastDrawDate()).isEqualTo(secondDate);
            final List<BanditArm> second = arms.findByGameOrderByColdWeightAscHotWeightAscRecentWindowAsc(game);
            assertThat(second).extracting(BanditArm::getId).containsExactlyElementsOf(
                    first.stream().map(BanditArm::getId).toList());
            assertThat(second).allSatisfy(arm -> assertThat(arm.trials()).isEqualTo(2 * trialsPerDraw));
        } finally {
            arms.deleteAll();
            states.deleteAll();
        }
    }

    @Test
    void servesGamesAndGradedStatsOnTheSameAiComparisonDates() throws Exception {
        final String game = "powerball";
        final LocalDate oldest = LocalDate.parse("2025-10-01");
        final LocalDate compared = oldest.plusDays(50);
        final LocalDate pending = compared.plusDays(1);
        final LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        draws.saveAll(IntStream.rangeClosed(0, 51).mapToObj(index -> {
            final Draw draw = Draw.builder().game(game).drawDate(oldest.plusDays(index)).source("ADMIN")
                    .mainNumbers(List.of(1, 2, 3, 4, 5)).extraNumbers(List.of(9)).createdAt(now).build();
            if (index < 51) {
                draw.markGraded(now);
            }
            return draw;
        }).toList());
        for (final LocalDate date : List.of(compared, pending)) {
            strategies.save(Strategy.builder().game(game).drawDate(date).model("test-model")
                    .coldWeight(new BigDecimal("0.2")).hotWeight(new BigDecimal("0.3")).recentWindow((short) 5)
                    .createdAt(now).build());
        }
        stats.saveAll(List.of(
                aggregate(game, compared, "WEIGHTED_AI", 1, 2, 10, 2, now),
                aggregate(game, compared, "RANDOM", 6, 3, 9, 0, now),
                aggregate(game, compared, "NAME_SEEDED", 0, 1, 1, 0, now),
                aggregate(game, pending, "WEIGHTED_AI", 1, 5, 25, 5, now),
                aggregate(game, oldest, "RANDOM", 1, 4, 20, 4, now)));
        final CollectStatus healthy = new CollectStatus(game);
        healthy.recordSuccess(now);
        statuses.save(healthy);

        mvc.perform(get("/api/games"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ready").value(false))
                .andExpect(jsonPath("$[0].nextDrawAt", endsWith("+09:00")))
                .andExpect(jsonPath("$[5].game").value(game))
                .andExpect(jsonPath("$[5].ready").value(true))
                .andExpect(jsonPath("$[5].rule.extra.pool").value("SEPARATE"));
        final CollectStatus alerted = statuses.findById(game).orElseThrow();
        alerted.changeAlert(CollectStatus.DELAY, now);
        statuses.save(alerted);
        mvc.perform(get("/api/games"))
                .andExpect(jsonPath("$[5].ready").value(false));

        mvc.perform(get("/api/stats/draws").param("game", game))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(10));
        mvc.perform(get("/api/stats/draws").param("game", game).param("limit", "51"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(50))
                .andExpect(jsonPath("$.rows[0].drawDate").value(compared.toString()))
                .andExpect(jsonPath("$.rows[0].totalPicks").value(6))
                .andExpect(jsonPath("$.rows[0].ranks[0]").value(2))
                .andExpect(jsonPath("$.rows[0].rank6Plus").value(3));
        mvc.perform(get("/api/stats/ai").param("game", game))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.drawCount").value(1))
                .andExpect(jsonPath("$.algorithms[0].algorithm").value("WEIGHTED_AI"))
                .andExpect(jsonPath("$.algorithms[0].picks").value(2))
                .andExpect(jsonPath("$.algorithms[0].avgMatchedExtra").value(1))
                .andExpect(jsonPath("$.algorithms[1].algorithm").value("RANDOM"))
                .andExpect(jsonPath("$.algorithms[1].picks").value(3))
                .andExpect(jsonPath("$.algorithms[1].avgMatchedMain").value(3));
        mvc.perform(get("/api/usa/powerball/draws/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.drawDate").value(pending.toString()))
                .andExpect(jsonPath("$.extra[0]").value(9));
        mvc.perform(get("/api/japan/powerball/draws/latest"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(get("/api/korea/powerball/draws/latest"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void servesStoredDrawsAndNeighborDatesOnlyForTheRequestedGame() throws Exception {
        final String route = "/api/japan/loto6/draws";
        final LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        final List<String> dates = List.of("2026-11-26", "2026-11-30", "2026-12-03");
        draws.saveAll(IntStream.of(2, 0, 1)
                .mapToObj(index -> Draw.builder().game("loto6").drawDate(LocalDate.parse(dates.get(index)))
                        .drawNo(2158 + index).source("ADMIN")
                        .mainNumbers(List.of(3, 11, 19, 25, 38, 42)).extraNumbers(List.of(7))
                        .createdAt(now).build())
                .toList());
        draws.save(Draw.builder().game("loto7").drawDate(LocalDate.parse("2026-11-27"))
                .source("ADMIN").mainNumbers(List.of(1, 2, 3, 4, 5, 6, 7)).extraNumbers(List.of(8, 9))
                .createdAt(now).build());

        mvc.perform(get(route + "/2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game").value("loto6"))
                .andExpect(jsonPath("$.drawDate").value("2026-11-30"))
                .andExpect(jsonPath("$.drawNo").value(2159))
                .andExpect(jsonPath("$.main", contains(3, 11, 19, 25, 38, 42)))
                .andExpect(jsonPath("$.extra", contains(7)))
                .andExpect(jsonPath("$.source").value("ADMIN"))
                .andExpect(jsonPath("$.prevDrawDate").value("2026-11-26"))
                .andExpect(jsonPath("$.nextDrawDate").value("2026-12-03"));
        mvc.perform(get(route + "/2026-11-26"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prevDrawDate").value(nullValue()))
                .andExpect(jsonPath("$.nextDrawDate").value("2026-11-30"));
        mvc.perform(get(route + "/2026-12-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prevDrawDate").value("2026-11-30"))
                .andExpect(jsonPath("$.nextDrawDate").value(nullValue()));
        mvc.perform(get(route + "/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.drawDate").value("2026-12-03"))
                .andExpect(jsonPath("$.prevDrawDate").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.nextDrawDate").doesNotHaveJsonPath());

        mvc.perform(get(route))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game").value("loto6"))
                .andExpect(jsonPath("$.dates", contains("2026-12-03", "2026-11-30", "2026-11-26")));
        mvc.perform(get("/api/usa/powerball/draws"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game").value("powerball"))
                .andExpect(jsonPath("$.dates").isEmpty());

        for (final String missing : List.of(route + "/2026-11-27", "/api/usa/loto6/draws/2026-11-30",
                "/api/usa/loto6/draws")) {
            mvc.perform(get(missing))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
        for (final String invalid : List.of("2026-2-03", "2026-02-30")) {
            mvc.perform(get(route + "/" + invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
    }

    @Test
    void generatesAndStoresOnlyPicksAndServesRecommendations(@Autowired final StrategyService service)
            throws Exception {
        final String route = "/api/japan/loto6";
        mvc.perform(get(route + "/recommendations")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        for (final String body : List.of(
                """
                {"algorithm":"RANDOM","count":1}
                """, """
                {"algorithm":"SEEDED","count":1,"birthday":"1990-05-17"}
                """, """
                {"algorithm":"NAME_SEEDED","count":1,"name":"홍길동"}
                """)) {
            mvc.perform(post(route + "/picks").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.sets[0].main.length()").value(6))
                    .andExpect(jsonPath("$.sets[0].extra").isEmpty())
                    .andExpect(jsonPath("$.name").doesNotExist())
                    .andExpect(jsonPath("$.birthday").doesNotExist());
        }
        assertThat(picks.findAll()).extracting(Pick::getAlgorithm)
                .containsExactlyInAnyOrder("RANDOM", "SEEDED", "NAME_SEEDED");
        assertThat(picks.findAll()).allSatisfy(pick -> assertThat(pick.getStrategyId()).isNull());

        for (final String name : List.of("", "   ", "가".repeat(21))) {
            mvc.perform(post(route + "/picks").contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"algorithm":"NAME_SEEDED","count":1,"name":"%s"}
                                    """.formatted(name)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        for (final String invalid : List.of(
                """
                {"algorithm":"WEIGHTED_AI","count":1}
                """, """
                {"algorithm":"NAME_SEEDED","count":1}
                """, """
                {"algorithm":"SEEDED","count":1,"birthday":"2025-02-30"}
                """, """
                {"algorithm":"RANDOM","count":1.5}
                """, """
                {"algorithm":"RANDOM","count":"1"}
                """)) {
            mvc.perform(post(route + "/picks").contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        assertThat(picks.count()).isEqualTo(3);
        final Strategy strategy = service.prepareNext("loto6");
        mvc.perform(get(route + "/recommendations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.drawDate").value(strategy.getDrawDate().toString()))
                .andExpect(jsonPath("$.strategy.fallback").value(true))
                .andExpect(jsonPath("$.strategy.reasonJa").value(nullValue()))
                .andExpect(jsonPath("$.strategy.reasonEn").value(nullValue()))
                .andExpect(jsonPath("$.strategy.replayDraws").value(nullValue()))
                .andExpect(jsonPath("$.strategy.armHitRate").value(nullValue()))
                .andExpect(jsonPath("$.strategy.randomHitRate").value(nullValue()))
                .andExpect(jsonPath("$.strategy.createdAt", endsWith("Z")))
                .andExpect(jsonPath("$.sets.length()").value(5));

        strategy.updateExplanation("전략 설명", "戦略の説明", "Strategy explanation");
        strategies.save(strategy);
        mvc.perform(get(route + "/recommendations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.strategy.reasonJa").value("戦略の説明"))
                .andExpect(jsonPath("$.strategy.reasonEn").value("Strategy explanation"));
    }

    @Test
    void alertsOnceOnRepeatedConflictsAndRecoveryEvenIfSlackFails() {
        final DrawInput original = powerball("2010-02-03", 17);
        when(source.fetch("powerball")).thenReturn(Optional.of(List.of(original)));
        when(slack.send(anyString())).thenReturn(SlackWebhookClient.Result.FAILED);
        assertThat(collector.collect("powerball").get(0).result()).isEqualTo(Result.SUCCESS);
        when(source.fetch("powerball")).thenReturn(Optional.of(List.of(powerball("2010-02-03", 18))));
        for (int i = 0; i < 4; i++) {
            assertThat(collector.collect("powerball").get(0).result()).isEqualTo(Result.FAILED);
        }
        verify(slack).send(contains("수집 3회 연속 실패"));
        verify(slack, times(1)).send(anyString());
        assertThat(statuses.findById("powerball").orElseThrow().getAlertState()).isEqualTo(CollectStatus.FAILURE);
        assertThat(draws.count()).isEqualTo(1);

        when(source.fetch("powerball")).thenReturn(Optional.of(List.of(powerball("2010-02-06", 18))));
        assertThat(collector.collect("powerball").get(0).result()).isEqualTo(Result.SUCCESS);
        assertThat(collector.collect("powerball").get(0).result()).isEqualTo(Result.NO_NEW);
        verify(slack).send(contains("수집 복구"));
        verify(slack, times(2)).send(anyString());
        assertThat(statuses.findById("powerball").orElseThrow().getAlertState()).isEqualTo(CollectStatus.NONE);
    }

    @Test
    void alertsOnceForMissingDueDrawAndRecoversWhenItArrives(
            @Autowired final DrawScheduleService schedule, @Autowired final NotifyProperties notifications) {
        final LocalDate due = schedule.latestDueDrawAt("powerball",
                Clock.systemUTC().instant().minus(notifications.delayGrace())).toLocalDate();
        when(slack.send(anyString())).thenReturn(SlackWebhookClient.Result.SENT);
        collector.checkDelays();
        collector.checkDelays();
        verify(slack).send(contains("Powerball 수집 지연 · 예정 회차 " + due));
        assertThat(statuses.findById("powerball").orElseThrow().getAlertState()).isEqualTo(CollectStatus.DELAY);

        when(source.fetch("powerball")).thenReturn(Optional.empty());
        assertThat(collector.collect("powerball").get(0).result()).isEqualTo(Result.NO_NEW);
        assertThat(statuses.findById("powerball").orElseThrow().getAlertState()).isEqualTo(CollectStatus.DELAY);
        when(source.fetch("powerball")).thenReturn(Optional.of(List.of(powerball(due.toString(), 17))));
        assertThat(collector.collect("powerball").get(0).result()).isEqualTo(Result.SUCCESS);
        collector.checkDelays();
        verify(slack).send(contains("Powerball 수집 복구"));
        assertThat(statuses.findById("powerball").orElseThrow().getAlertState()).isEqualTo(CollectStatus.NONE);
    }

    @Test
    void servesSwaggerWithoutAdminTokenAndDocumentsAdminHeader() throws Exception {
        final String body = mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        final JsonNode paths = JsonMapper.builder().build().readTree(body).path("paths");
        assertThat(paths.path("/api/games").path("get").isObject()).isTrue();
        assertThat(paths.path(STATUS_URL).path("get").path("parameters").get(0).path("name").stringValue())
                .isEqualTo(TOKEN_HEADER);
    }

    @Test
    void chatsOverWebSocketAndSupportsAdminModeration() throws Exception {
        final ChatPeer first = new ChatPeer(port);
        final ChatPeer second = new ChatPeer(port);
        try {
            assertThat(first.event("HISTORY").path("messages").size()).isZero();
            assertThat(second.event("HISTORY").path("messages").size()).isZero();

            first.socket.sendText("{", true).join();
            first.error("INVALID_MESSAGE");
            first.send("럭키", "가".repeat(201));
            first.error("TOO_LONG");
            first.send("가".repeat(13), "안녕하세요");
            first.error("INVALID_MESSAGE");
            first.send("럭키", "https://example.test");
            first.error("LINK_NOT_ALLOWED");
            first.send("럭키", "씨발");
            first.error("BLOCKED_WORD");

            first.send("럭키", "좋아요.감사합니다");
            final JsonNode message = first.event("MESSAGE");
            final String id = message.path("id").stringValue();
            assertThat(second.event("MESSAGE")).isEqualTo(message);
            assertThat(message.path("text").stringValue()).isEqualTo("좋아요.감사합니다");
            assertThat(message.path("sentAt").stringValue()).endsWith("Z");
            assertThat(message.has("ip")).isFalse();
            second.send("럭키", "간격 위반");
            second.error("RATE_LIMITED");

            final ChatPeer late = new ChatPeer(port);
            try {
                final JsonNode history = late.event("HISTORY").path("messages");
                assertThat(history.size()).isEqualTo(1);
                assertThat(history.get(0).path("id").stringValue()).isEqualTo(id);
                assertThat(history.get(0).has("ip")).isFalse();
            } finally {
                late.socket.abort();
            }

            final String deleteRoute = "/api/admin/chat/messages/" + id;
            mvc.perform(delete(deleteRoute)).andExpect(status().isUnauthorized());
            mvc.perform(delete(deleteRoute).header(TOKEN_HEADER, TOKEN)).andExpect(status().isNoContent());
            assertThat(first.event("DELETED").path("id").stringValue()).isEqualTo(id);
            assertThat(second.event("DELETED").path("id").stringValue()).isEqualTo(id);
            mvc.perform(delete(deleteRoute).header(TOKEN_HEADER, TOKEN)).andExpect(status().isNotFound());

            final String bans = "/api/admin/chat/bans";
            mvc.perform(post(bans).header(TOKEN_HEADER, TOKEN).contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"ip":"localhost"}
                                    """))
                    .andExpect(status().isBadRequest());
            mvc.perform(post(bans).header(TOKEN_HEADER, TOKEN).contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"ip":"127.0.0.1"}
                                    """))
                    .andExpect(status().isNoContent());
            first.send("럭키", "차단 대상");
            first.error("BANNED");
        } finally {
            first.socket.abort();
            second.socket.abort();
        }
    }

    private DrawPickStats aggregate(final String game, final LocalDate date, final String algorithm, final int rank,
            final int count, final int mainSum, final int extraSum, final LocalDateTime now) {
        return DrawPickStats.builder().game(game).drawDate(date).algorithm(algorithm).prizeRank((byte) rank)
                .pickCount(count).matchedMainSum(mainSum).matchedExtraSum(extraSum).createdAt(now).build();
    }

    private static final class ChatPeer implements WebSocket.Listener {

        private final BlockingQueue<String> received = new LinkedBlockingQueue<>();
        private final StringBuilder fragments = new StringBuilder();
        private final JsonMapper mapper = JsonMapper.builder().build();
        private final WebSocket socket;

        private ChatPeer(final int port) {
            socket = HttpClient.newHttpClient().newWebSocketBuilder().connectTimeout(Duration.ofSeconds(5))
                    .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws/chat"), this)
                    .orTimeout(5, TimeUnit.SECONDS).join();
        }

        @Override
        public CompletionStage<?> onText(
                final WebSocket webSocket, final CharSequence data, final boolean last) {
            fragments.append(data);
            if (last) {
                received.add(fragments.toString());
                fragments.setLength(0);
            }
            webSocket.request(1);
            return null;
        }

        private void send(final String nickname, final String text) {
            socket.sendText(mapper.writeValueAsString(Map.of(
                    "type", "SEND", "nickname", nickname, "text", text)), true).join();
        }

        private JsonNode event(final String type) throws InterruptedException {
            final String body = received.poll(5, TimeUnit.SECONDS);
            assertThat(body).as("WebSocket event %s", type).isNotNull();
            final JsonNode result = mapper.readTree(body);
            assertThat(result.path("type").stringValue()).isEqualTo(type);
            return result;
        }

        private void error(final String code) throws InterruptedException {
            assertThat(event("ERROR").path("code").stringValue()).isEqualTo(code);
        }
    }

    private Pick pick(final String game, final LocalDate date, final String algorithm, final Long strategyId,
                      final List<Integer> main, final int extra, final LocalDateTime created) {
        return Pick.builder().game(game).drawDate(date).algorithm(algorithm).strategyId(strategyId)
                .mainNumbers(main).extraNumbers(List.of(extra)).createdAt(created).build();
    }

    private DrawInput powerball(final String date, final int firstMain) {
        return new DrawInput("powerball", LocalDate.parse(date), null,
                List.of(firstMain, 22, 36, 37, 52), List.of(24));
    }

    private String koreaPage() throws IOException {
        return new ClassPathResource("collector/dhlottery.json").getContentAsString(StandardCharsets.UTF_8)
                .replace("1204", "3").replace("1203", "2")
                .replace("20251227", "20021221").replace("20251220", "20021214");
    }

    private String australiaPage() throws IOException {
        return new ClassPathResource("collector/lotterywest-ten.json").getContentAsString(StandardCharsets.UTF_8);
    }

    private void koreaResponse(final String query, final String body) {
        when(sourceHttp.get(URI.create(KOREA_SOURCE_URL + query)))
                .thenReturn(Optional.of(body.getBytes(StandardCharsets.UTF_8)));
    }
}

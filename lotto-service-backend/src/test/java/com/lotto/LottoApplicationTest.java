package com.lotto;

import com.lotto.common.collector.DrawCollector.Source;
import com.lotto.common.collector.DrawInput;
import com.lotto.common.config.LottoScheduler;
import com.lotto.common.entity.CollectStatus;
import com.lotto.common.entity.Draw;
import com.lotto.common.entity.DrawPickStats;
import com.lotto.common.entity.Pick;
import com.lotto.common.entity.Strategy;
import com.lotto.common.properties.RetentionProperties;
import com.lotto.common.repository.AiStatusRepository;
import com.lotto.common.repository.CollectStatusRepository;
import com.lotto.common.repository.DrawPickStatsRepository;
import com.lotto.common.repository.DrawRepository;
import com.lotto.common.repository.PickRepository;
import com.lotto.common.repository.StrategyRepository;
import com.lotto.common.service.CollectService;
import com.lotto.common.service.CollectService.Result;
import com.lotto.common.service.GameRuleService;
import com.lotto.common.service.GradeService;
import com.lotto.common.service.StatsService;
import com.lotto.common.service.StrategyService;
import com.lotto.usa.collector.NyOpenDataClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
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

@Testcontainers
@SpringBootTest(properties = {
        "lotto.api.admin-token=test-admin-token",
        "lotto.ai.enabled=false",
        "lotto.collector.japan.base-url=http://127.0.0.1:1/"
})
class LottoApplicationTest {

    private static final String TOKEN_HEADER = "X-Admin-Token";
    private static final String TOKEN = "test-admin-token";
    private static final String DRAWS_URL = "/api/admin/draws";
    private static final String COLLECT_URL = "/api/admin/collect";
    private static final String STATUS_URL = "/api/admin/collect/status";

    @Container
    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

    @MockitoBean
    private NyOpenDataClient source;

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
                .andExpect(jsonPath("$.games.length()").value(4))
                .andExpect(jsonPath("$.games[3].game").value("powerball"))
                .andExpect(jsonPath("$.games[3].latestDrawDate").value("2010-02-03"))
                .andExpect(jsonPath("$.games[3].lastSuccessAt").isString())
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

    private Pick pick(final String game, final LocalDate date, final String algorithm, final Long strategyId,
                      final List<Integer> main, final int extra, final LocalDateTime created) {
        return Pick.builder().game(game).drawDate(date).algorithm(algorithm).strategyId(strategyId)
                .mainNumbers(main).extraNumbers(List.of(extra)).createdAt(created).build();
    }

    private DrawInput powerball(final String date, final int firstMain) {
        return new DrawInput("powerball", LocalDate.parse(date), null,
                List.of(firstMain, 22, 36, 37, 52), List.of(24));
    }
}

package com.lotto;

import com.lotto.common.collector.DrawCollector.Source;
import com.lotto.common.collector.DrawInput;
import com.lotto.common.entity.CollectStatus;
import com.lotto.common.repository.AiStatusRepository;
import com.lotto.common.repository.CollectStatusRepository;
import com.lotto.common.repository.DrawRepository;
import com.lotto.common.service.CollectService;
import com.lotto.common.service.CollectService.Result;
import com.lotto.usa.collector.NyOpenDataClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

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
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.reactive.function.client.WebClient;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@Testcontainers
@SpringBootTest(properties = {
        "lotto.api.admin-token=test-admin-token",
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
            @Autowired final AiStatusRepository aiStatusRepository, @Autowired final WebClient.Builder webClient) {
        assertThat(aiStatusRepository.findAll())
                .singleElement()
                .satisfies(status -> {
                    assertThat(status.getId()).isEqualTo((byte) 1);
                    assertThat(status.getConsecutiveFailures()).isZero();
                    assertThat(status.getUpdatedAt()).isNotNull();
                });
        assertThat(webClient).isNotNull();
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

    private DrawInput powerball(final String date, final int firstMain) {
        return new DrawInput("powerball", LocalDate.parse(date), null,
                List.of(firstMain, 22, 36, 37, 52), List.of(24));
    }
}

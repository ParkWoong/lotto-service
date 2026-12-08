package com.lotto.common.service;

import com.lotto.common.ai.OllamaClient;
import com.lotto.common.ai.OllamaClient.Decision;
import com.lotto.common.ai.OllamaClient.Failure;
import com.lotto.common.ai.OllamaClient.Result;
import com.lotto.common.config.PropertiesConfig;
import com.lotto.common.entity.AiStatus;
import com.lotto.common.entity.BanditArm;
import com.lotto.common.entity.Draw;
import com.lotto.common.entity.DrawPickStats;
import com.lotto.common.entity.Strategy;
import com.lotto.common.notify.CollectAlertService;
import com.lotto.common.notify.SlackWebhookClient;
import com.lotto.common.properties.AiProperties;
import com.lotto.common.properties.NotifyProperties;
import com.lotto.common.properties.PickProperties;
import com.lotto.common.repository.AiStatusRepository;
import com.lotto.common.repository.DrawPickStatsRepository;
import com.lotto.common.repository.DrawRepository;
import com.lotto.common.repository.PickRepository;
import com.lotto.common.repository.StrategyRepository;
import com.lotto.common.service.BanditService.Selection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OllamaStrategyTest {

    private static final String GAME = "powerball";
    private static final Clock CLOCK = GameFixtures.clockAt("2026-12-06T00:00:00Z");
    private static final LocalDate DATE = LocalDate.parse("2026-12-05");
    private static final String DECISION = """
            {"cold_weight":0.2,"hot_weight":0.3,"recent_window":5,"reason":"전략 설명"}
            """;
    private static final ApplicationContextRunner CONFIG = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(PropertiesConfig.class)
            .withPropertyValues("lotto.ai.enabled=true");
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    @ParameterizedTest
    @EnumSource(Scenario.class)
    void storesStrategyOrFallbackWithExpectedAttempts(final Scenario scenario) throws IOException {
        final Queue<String> attempts = new ConcurrentLinkedQueue<>();
        final Queue<String> requests = new ConcurrentLinkedQueue<>();
        final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        final String url = "http://127.0.0.1:" + server.getAddress().getPort();

        CONFIG.withPropertyValues("lotto.ai.url=" + url, "lotto.ai.model=test-model",
                "lotto.ai.connect-timeout=1s", "lotto.ai.read-timeout=2s",
                "lotto.ai.retry.max-attempts=2", "lotto.ai.retry.backoff=5ms").run(context -> {
                    final AiProperties ai = context.getBean(AiProperties.class);
                    server.createContext(ai.healthPath(), exchange -> respond(exchange,
                            """
                            {"models":[{"name":"test-model","model":"test-model","size":123}]}
                            """));
                    server.createContext(ai.path(), exchange -> {
                        final String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                        requests.add(body);
                        final JsonNode request = MAPPER.readTree(body);
                        if ("text".equals(request.path("format").path("required").get(0).stringValue())) {
                            final String prompt = request.path("messages").get(0).path("content").stringValue();
                            final String text = prompt.contains("Japanese") ? "  戦略の説明  " : "  Strategy explanation  ";
                            final String content = scenario == Scenario.NORMAL
                                    ? MAPPER.writeValueAsString(Map.of("text", text)) : "{}";
                            respond(exchange, chatResponse(content));
                            return;
                        }
                        if (scenario != Scenario.TIMEOUT) {
                            final String content = switch (scenario) {
                                case OUT_OF_RANGE -> DECISION.replace("0.2", "1.2");
                                case BROKEN_JSON -> "{";
                                default -> DECISION;
                            };
                            respond(exchange, """
                                    {"done":true,"message":{"content":%s,"role":"assistant"},
                                     "total_duration":12345678,"load_duration":2345678,"eval_count":17,
                                     "done_reason":"stop"}
                                    """.formatted(MAPPER.writeValueAsString(content)));
                        }
                    });
                    server.start();
                    try {
                        if (scenario == Scenario.CONNECTION_REFUSED) {
                            server.stop(0);
                        }
                        final WebClient.Builder builder = WebClient.builder().filter((request, next) -> {
                            attempts.add(request.url().getPath());
                            return next.exchange(request);
                        });
                        final StrategyRepository strategies = mock(StrategyRepository.class);
                        final PickRepository picks = mock(PickRepository.class);
                        final AiStatusRepository statuses = mock(AiStatusRepository.class);
                        final AiStatus status = mock(AiStatus.class);
                        when(statuses.findAiStatusById((byte) 1)).thenReturn(Optional.of(status));
                        when(strategies.save(any(Strategy.class))).thenAnswer(call -> {
                            final Strategy strategy = call.getArgument(0);
                            ReflectionTestUtils.setField(strategy, "id", 1L);
                            when(strategies.findById(1L)).thenReturn(Optional.of(strategy));
                            return strategy;
                        });
                        final DrawRepository draws = mock(DrawRepository.class);
                        final DrawPickStatsRepository stats = mock(DrawPickStatsRepository.class);
                        if (scenario == Scenario.NORMAL) {
                            final LocalDate prior = DATE.minusDays(3);
                            final Draw previous = Draw.builder().drawDate(prior)
                                    .mainNumbers(List.of(1, 2, 3, 4, 5)).extraNumbers(List.of(11)).build();
                            when(draws.findByGameAndDrawDateGreaterThanEqualAndDrawDateLessThanOrderByDrawDateDesc(
                                    GAME, LocalDate.parse("2015-10-07"), DATE)).thenReturn(List.of(previous));
                            when(draws.findByGameAndDrawDateLessThanAndGradedAtIsNotNullOrderByDrawDateDesc(
                                    GAME, DATE, Limit.of(ai.feedbackDraws()))).thenReturn(List.of(previous));
                            when(strategies.findByGameAndDrawDateInAndScoredAtIsNotNull(GAME, List.of(prior)))
                                    .thenReturn(List.of(Strategy.builder().drawDate(prior)
                                            .coldWeight(new BigDecimal("0.5")).hotWeight(new BigDecimal("0.5"))
                                            .recentWindow((short) 10).scoreAvgMain(new BigDecimal("1.4"))
                                            .scoreAvgExtra(new BigDecimal("0.4")).scoreBestRank((byte) 1).build()));
                            when(stats.findByGameAndDrawDateInAndAlgorithm(GAME, List.of(prior), "RANDOM"))
                                    .thenReturn(List.of(
                                            DrawPickStats.builder().drawDate(prior).pickCount(1)
                                                    .matchedMainSum(1).build(),
                                            DrawPickStats.builder().drawDate(prior).pickCount(1)
                                                    .matchedMainSum(5).matchedExtraSum(1).build()));
                        }
                        final StrategyService service = service(ai, context.getBean(PickProperties.class),
                                new OllamaClient(builder, MAPPER, ai), strategies, picks, statuses, draws, stats);

                        final Strategy strategy = service.prepareNext(GAME);
                        assertThat(strategy.getDrawDate()).isEqualTo(DATE);
                        if (scenario == Scenario.NORMAL) {
                            assertThat(strategy.isFallback()).isFalse();
                            assertThat(strategy.getFallbackReason()).isNull();
                            assertThat(strategy.getColdWeight()).isEqualByComparingTo("0.2");
                            assertThat(strategy.getHotWeight()).isEqualByComparingTo("0.3");
                            assertThat(strategy.getRecentWindow()).isEqualTo((short) 5);
                            assertThat(strategy.getReason()).isEqualTo("전략 설명");
                            assertThat(strategy.getReasonJa()).isEqualTo("戦略の説明");
                            assertThat(strategy.getReasonEn()).isEqualTo("Strategy explanation");
                            assertThat(strategy.getTotalDurationMs()).isEqualTo(12);
                            assertThat(strategy.getLoadDurationMs()).isEqualTo(2);
                            assertThat(strategy.getEvalCount()).isEqualTo(17);
                            verify(status).recordSuccess(any());
                            assertRequest(requests.element(), ai);
                            assertThat(requests.stream().skip(1).map(MAPPER::readTree)).allSatisfy(request -> {
                                assertThat(request.path("model").stringValue()).isEqualTo(ai.model());
                                assertThat(request.path("think").isBoolean()).isTrue();
                                assertThat(request.path("think").booleanValue()).isFalse();
                                assertThat(request.path("format").path("properties").path("text").path("maxLength")
                                        .intValue()).isEqualTo(600);
                                assertThat(request.path("messages").get(0).path("content").stringValue())
                                        .contains("전략 설명");
                            });
                        } else {
                            assertThat(strategy.isFallback()).isTrue();
                            assertThat(strategy.getFallbackReason()).isEqualTo(scenario.failure.name());
                            assertThat(strategy.getColdWeight()).isEqualByComparingTo("0.5");
                            assertThat(strategy.getHotWeight()).isEqualByComparingTo("0.5");
                            assertThat(strategy.getRecentWindow()).isEqualTo((short) 10);
                            assertThat(strategy.getReason()).isEqualTo("기본 가중치를 사용했습니다.");
                            assertThat(strategy.getReasonJa()).isNull();
                            assertThat(strategy.getReasonEn()).isNull();
                            verify(status).recordFailure(any(), any());
                        }

                        if (scenario == Scenario.CONNECTION_REFUSED) {
                            assertThat(attempts).containsExactly(ai.healthPath(), ai.healthPath(),
                                    ai.path(), ai.path(), ai.path(), ai.path());
                            assertThat(requests).isEmpty();
                        } else if (scenario == Scenario.TIMEOUT) {
                            assertThat(attempts).containsExactly(ai.healthPath(), ai.path(), ai.path(), ai.path(), ai.path());
                            assertThat(requests).hasSize(4);
                        } else {
                            assertThat(attempts).containsExactly(ai.healthPath(), ai.path(), ai.path(), ai.path());
                            assertThat(requests).hasSize(3);
                        }
                    } finally {
                        if (scenario != Scenario.CONNECTION_REFUSED) {
                            server.stop(0);
                        }
                    }
                });
    }

    @Test
    void rejectsInvalidTranslationContent() {
        CONFIG.run(context -> {
            final AiProperties ai = context.getBean(AiProperties.class);
            for (final String content : List.of("{", "null", "{\"text\":42}", "{\"text\":\"  \"}",
                    "{\"text\":\"ok\"} {}", "{\"text\":\"" + "a".repeat(601) + "\"}")) {
                final WebClient.Builder builder = WebClient.builder().exchangeFunction(request ->
                        Mono.just(ClientResponse.create(HttpStatus.OK).body(chatResponse(content)).build()));
                final OllamaClient client = new OllamaClient(builder, MAPPER, ai);

                assertThat(client.translate(GAME, DATE, Locale.ENGLISH, "설명")).as(content).isEmpty();
            }
        });
    }

    @Test
    void manualRefreshUpdatesOnlyExplanationAndKeepsItWhenOllamaFails() {
        CONFIG.run(context -> {
            final OllamaClient ollama = mock(OllamaClient.class);
            final StrategyRepository strategies = mock(StrategyRepository.class);
            final PickRepository picks = mock(PickRepository.class);
            final Strategy existing = Strategy.builder().id(1L).game(GAME).drawDate(DATE)
                    .coldWeight(new BigDecimal("0.25")).hotWeight(new BigDecimal("0.5")).recentWindow((short) 10)
                    .reason("이전 설명").reasonJa("旧").reasonEn("Old").replayDraws(10)
                    .armHitRate(new BigDecimal("0.125")).randomHitRate(new BigDecimal("0.1")).build();
            when(strategies.findByGameAndDrawDate(GAME, DATE)).thenReturn(Optional.of(existing));
            when(strategies.findById(1L)).thenReturn(Optional.of(existing));
            when(ollama.explain(any(), anyString(), any())).thenReturn(Optional.of("새 설명"), Optional.empty());
            when(ollama.translate(GAME, DATE, Locale.JAPANESE, "새 설명")).thenReturn(Optional.of("新しい説明"));
            when(ollama.translate(GAME, DATE, Locale.ENGLISH, "새 설명")).thenReturn(Optional.empty(),
                    Optional.of("New explanation"));

            final StrategyService service = service(context.getBean(AiProperties.class),
                    context.getBean(PickProperties.class), ollama, strategies, picks,
                    mock(AiStatusRepository.class), mock(DrawRepository.class), mock(DrawPickStatsRepository.class));

            assertThat(service.prepareNext(GAME, true)).isSameAs(existing);
            assertThat(existing.getReason()).isEqualTo("새 설명");
            assertThat(existing.getReasonJa()).isEqualTo("新しい説明");
            assertThat(existing.getReasonEn()).isNull();

            assertThat(service.prepareNext(GAME, true).getReason()).isEqualTo("새 설명");
            assertThat(existing.getReasonEn()).isEqualTo("New explanation");
            assertThat(existing.getColdWeight()).isEqualByComparingTo("0.25");
            assertThat(existing.getHotWeight()).isEqualByComparingTo("0.5");
            assertThat(existing.getRecentWindow()).isEqualTo((short) 10);
            assertThat(existing.getReplayDraws()).isEqualTo(10);
            verify(ollama).translate(GAME, DATE, Locale.JAPANESE, "새 설명");
            verifyNoInteractions(picks);
        });
    }

    @Test
    void scheduledPreparationRetriesOnlyTheMissingTranslation() {
        CONFIG.run(context -> {
            final OllamaClient ollama = mock(OllamaClient.class);
            final StrategyRepository strategies = mock(StrategyRepository.class);
            final PickRepository picks = mock(PickRepository.class);
            final PickProperties pickProperties = context.getBean(PickProperties.class);
            final Strategy existing = Strategy.builder().id(1L).game(GAME).drawDate(DATE)
                    .reason("원문").reasonJa("既存の説明").build();
            when(strategies.findByGameAndDrawDate(GAME, DATE)).thenReturn(Optional.of(existing));
            when(strategies.findById(1L)).thenReturn(Optional.of(existing));
            when(picks.countByStrategyIdAndAlgorithm(1L, "WEIGHTED_AI")).thenReturn(pickProperties.maxCount());
            when(ollama.translate(GAME, DATE, Locale.ENGLISH, "원문")).thenReturn(Optional.of("Explanation"));
            final StrategyService service = service(context.getBean(AiProperties.class), pickProperties, ollama,
                    strategies, picks, mock(AiStatusRepository.class), mock(DrawRepository.class),
                    mock(DrawPickStatsRepository.class));

            final Strategy strategy = service.prepareNext(GAME);

            assertThat(strategy.getReason()).isEqualTo("원문");
            assertThat(strategy.getReasonJa()).isEqualTo("既存の説明");
            assertThat(strategy.getReasonEn()).isEqualTo("Explanation");
            verify(ollama).translate(GAME, DATE, Locale.ENGLISH, "원문");
            verifyNoMoreInteractions(ollama);
        });
    }

    @Test
    void existingStrategyAndPicksSkipOllama() {
        CONFIG.run(context -> {
            final OllamaClient ollama = mock(OllamaClient.class);
            final StrategyRepository strategies = mock(StrategyRepository.class);
            final PickRepository picks = mock(PickRepository.class);
            final AiStatusRepository statuses = mock(AiStatusRepository.class);
            final PickProperties pickProperties = context.getBean(PickProperties.class);
            final Strategy existing = Strategy.builder().id(1L).game(GAME).drawDate(DATE).build();
            when(strategies.findByGameAndDrawDate(GAME, DATE)).thenReturn(Optional.of(existing));
            when(picks.countByStrategyIdAndAlgorithm(1L, "WEIGHTED_AI")).thenReturn(pickProperties.maxCount());

            final StrategyService service = service(context.getBean(AiProperties.class),
                    pickProperties, ollama, strategies, picks, statuses,
                    mock(DrawRepository.class), mock(DrawPickStatsRepository.class));
            assertThat(service.prepareNext(GAME)).isSameAs(existing);
            verifyNoInteractions(ollama, statuses);
        });
    }

    @Test
    void alertsOnceAcrossGamesAfterThreeConsecutiveFailuresAndResetsOnSuccess() {
        CONFIG.run(context -> {
            final AiProperties ai = context.getBean(AiProperties.class);
            final PickProperties pickProperties = context.getBean(PickProperties.class);
            final GameRuleService rules = GameFixtures.rules(CLOCK);
            final ResourceBundleMessageSource messages = messageSource();
            final SlackWebhookClient slack = mock(SlackWebhookClient.class);
            when(slack.send(anyString())).thenReturn(SlackWebhookClient.Result.SENT);
            final CollectAlertService alerts = new CollectAlertService(context.getBean(NotifyProperties.class),
                    slack, messages, rules);
            final AiStatus status = org.springframework.beans.BeanUtils.instantiateClass(AiStatus.class);
            final AiStatusRepository statuses = mock(AiStatusRepository.class);
            when(statuses.findAiStatusById((byte) 1)).thenReturn(Optional.of(status));
            final OllamaClient ollama = mock(OllamaClient.class);
            when(ollama.recommend(anyString(), any(), anyString()))
                    .thenReturn(Result.fallback(Failure.UNAVAILABLE), Result.fallback(Failure.UNAVAILABLE),
                            Result.fallback(Failure.UNAVAILABLE), Result.fallback(Failure.UNAVAILABLE),
                            new Result(new Decision(new BigDecimal("0.2"), new BigDecimal("0.3"), 5, "전략"),
                                    null, null, null, null));
            final StrategyRepository strategies = mock(StrategyRepository.class);
            when(strategies.save(any())).thenAnswer(call -> call.getArgument(0));
            final StrategyService service = new StrategyService(ai, pickProperties, mock(BanditService.class),
                    new DrawScheduleService(rules, CLOCK), rules, new PickEngine(rules, pickProperties, CLOCK), mock(DrawRepository.class),
                    mock(DrawPickStatsRepository.class), strategies, mock(PickRepository.class), statuses,
                    ollama, messages, CLOCK, immediateTransaction(), alerts);
            service.prepareNext("loto6");
            service.prepareNext("loto7");
            verifyNoInteractions(slack);
            service.prepareNext("powerball");
            service.prepareNext("megamillions");
            verify(slack).send(contains("Powerball AI 3회 연속 실패"));
            verify(slack, times(1)).send(anyString());
            assertThat(status.getConsecutiveFailures()).isEqualTo(4);
            assertThat(status.getAlertedAt()).isNotNull();

            service.prepareNext("loto6");
            assertThat(status.getConsecutiveFailures()).isZero();
            assertThat(status.getAlertedAt()).isNull();
        });
    }

    @ParameterizedTest
    @EnumSource(BanditScenario.class)
    void appliesBanditChoiceAndLimitsOllamaRefinement(final BanditScenario scenario) {
        CONFIG.withPropertyValues("lotto.ai.enabled=" + (scenario != BanditScenario.DISABLED)).run(context -> {
            final AiProperties ai = context.getBean(AiProperties.class);
            final PickProperties pickProperties = context.getBean(PickProperties.class);
            final GameRuleService rules = GameFixtures.rules(CLOCK);
            final OllamaClient ollama = mock(OllamaClient.class);
            final BanditService bandit = mock(BanditService.class);
            final LocalDateTime now = DATE.atStartOfDay();
            final BanditArm arm = new BanditArm(GAME, new BigDecimal("0.25"), new BigDecimal("0.50"), (short) 10, now);
            arm.record(25, 225, now);
            when(bandit.select(anyString(), any(), any(), any())).thenReturn(new Selection(arm, List.of(arm), 10));
            final Result result = switch (scenario) {
                case DISABLED -> null;
                case UNAVAILABLE -> Result.fallback(Failure.UNAVAILABLE);
                case INSIDE -> new Result(new Decision(new BigDecimal("0.35"), new BigDecimal("0.40"), 15,
                        "조정 설명"), null, null, null, null);
                case OUTSIDE_WEIGHT -> new Result(new Decision(new BigDecimal("0.36"), new BigDecimal("0.40"), 15,
                        "조정 설명"), null, null, null, null);
                case OUTSIDE_WINDOW -> new Result(new Decision(new BigDecimal("0.35"), new BigDecimal("0.40"), 16,
                        "조정 설명"), null, null, null, null);
            };
            when(ollama.recommend(anyString(), any(), anyString())).thenReturn(result);
            final AiStatusRepository statuses = mock(AiStatusRepository.class);
            when(statuses.findAiStatusById((byte) 1)).thenReturn(Optional.of(mock(AiStatus.class)));
            final StrategyRepository strategies = mock(StrategyRepository.class);
            when(strategies.save(any(Strategy.class))).thenAnswer(call -> {
                final Strategy strategy = call.getArgument(0);
                ReflectionTestUtils.setField(strategy, "id", 1L);
                return strategy;
            });
            final StrategyService service = new StrategyService(ai, pickProperties, bandit,
                    new DrawScheduleService(rules, CLOCK), rules, new PickEngine(rules, pickProperties, CLOCK),
                    mock(DrawRepository.class), mock(DrawPickStatsRepository.class), strategies,
                    mock(PickRepository.class), statuses, ollama, messageSource(), CLOCK,
                    immediateTransaction(), mock(CollectAlertService.class));

            final Strategy strategy = service.prepareNext(GAME);

            assertThat(strategy.getReplayDraws()).isEqualTo(10);
            assertThat(strategy.getArmHitRate()).isEqualByComparingTo("0.100000");
            assertThat(strategy.getRandomHitRate()).isEqualByComparingTo("0.072464");
            final boolean refined = scenario == BanditScenario.INSIDE;
            assertThat(strategy.getColdWeight()).isEqualByComparingTo(refined ? "0.35" : "0.25");
            assertThat(strategy.getHotWeight()).isEqualByComparingTo(refined ? "0.40" : "0.50");
            assertThat(strategy.getRecentWindow()).isEqualTo((short) (refined ? 15 : 10));
            if (refined) {
                assertThat(strategy.getReason()).isEqualTo("조정 설명");
            } else {
                assertThat(strategy.getReason()).contains("10회", "10.00%", "7.25%");
            }
            final Failure failure = scenario == BanditScenario.DISABLED ? Failure.DISABLED : result.failure();
            assertThat(strategy.isFallback()).isEqualTo(failure != null);
            assertThat(strategy.getFallbackReason()).isEqualTo(failure == null ? null : failure.name());
            if (scenario == BanditScenario.DISABLED) {
                verifyNoInteractions(ollama);
            } else {
                verify(ollama).recommend(anyString(), any(), contains("선택 0.25/0.5/10 10.00%, 상위 "
                        + "0.25/0.5/10 10.00%, 랜덤 기대 7.25%"));
            }
        });
    }

    private enum BanditScenario {
        DISABLED, UNAVAILABLE, INSIDE, OUTSIDE_WEIGHT, OUTSIDE_WINDOW
    }

    @Test
    @Tag("live")
    void receivesValidStructuredStrategyFromOllama() {
        CONFIG.run(context -> {
            final AiProperties ai = context.getBean(AiProperties.class);
            final String prompt = ai.prompt().getContentAsString(StandardCharsets.UTF_8)
                    .formatted("Powerball", 5, 1, 69, 1, 1, 26, "SEPARATE", 0, "-", "-", "-",
                            "-", "-", 100.0 * 5 / 69, ai.bandit().refineWeightDelta(), ai.bandit().refineWindowDelta());
            final var result = new OllamaClient(WebClient.builder(), MAPPER, ai).recommend(GAME, DATE, prompt);
            assertThat(result.failure()).isNull();
            assertThat(result.decision()).isNotNull();
            assertThat(result.evalCount()).isPositive();
        });
    }

    private StrategyService service(final AiProperties ai, final PickProperties pickProperties, final OllamaClient aiClient,
                                    final StrategyRepository strategies, final PickRepository picks,
                                    final AiStatusRepository statuses, final DrawRepository draws,
                                    final DrawPickStatsRepository stats) {
        final GameRuleService rules = GameFixtures.rules(CLOCK);
        return new StrategyService(ai, pickProperties, mock(BanditService.class),
                new DrawScheduleService(rules, CLOCK), rules, new PickEngine(rules, pickProperties, CLOCK), draws, stats, strategies, picks, statuses,
                aiClient, messageSource(), CLOCK, immediateTransaction(), mock(CollectAlertService.class));
    }

    private ResourceBundleMessageSource messageSource() {
        final ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("messages");
        messages.setDefaultEncoding("UTF-8");
        return messages;
    }

    private TransactionTemplate immediateTransaction() {
        final TransactionTemplate transaction = mock(TransactionTemplate.class);
        when(transaction.execute(any())).thenAnswer(call ->
                call.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        return transaction;
    }

    private void assertRequest(final String body, final AiProperties ai) {
        final JsonNode request = MAPPER.readTree(body);
        assertThat(request.path("model").stringValue()).isEqualTo(ai.model());
        assertThat(request.path("stream").isBoolean()).isTrue();
        assertThat(request.path("stream").booleanValue()).isFalse();
        assertThat(request.path("think").booleanValue()).isFalse();
        assertThat(request.path("keep_alive").stringValue()).isEqualTo("30m");
        assertThat(request.path("options").path("temperature").doubleValue()).isEqualTo(ai.temperature());
        assertThat(request.path("format").path("required").size()).isEqualTo(4);
        assertThat(request.path("format").path("properties").path("recent_window").path("minimum").intValue())
                .isEqualTo(ai.bounds().minWindow());
        assertThat(request.path("messages").get(0).path("content").stringValue())
                .contains("Powerball", "1,2,3,4,5 / 6,7,8,9,10", "2026-12-02,0.5/0.5/10,1.4/0.4/1,3/0.5");
    }

    private void respond(final HttpExchange exchange, final String text) throws IOException {
        final byte[] body = text.getBytes(StandardCharsets.UTF_8);
        try (exchange) {
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
        }
    }

    private static String chatResponse(final String content) {
        return """
                {"done":true,"message":{"content":%s}}
                """.formatted(MAPPER.writeValueAsString(content));
    }

    private enum Scenario {
        NORMAL(null),
        OUT_OF_RANGE(Failure.INVALID_RESPONSE),
        BROKEN_JSON(Failure.INVALID_RESPONSE),
        TIMEOUT(Failure.TIMEOUT),
        CONNECTION_REFUSED(Failure.CONNECTION);

        private final Failure failure;

        Scenario(final Failure failure) {
            this.failure = failure;
        }
    }
}

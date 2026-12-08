package com.lotto.common.service;

import com.lotto.common.ai.OllamaClient;
import com.lotto.common.ai.OllamaClient.Decision;
import com.lotto.common.ai.OllamaClient.Failure;
import com.lotto.common.ai.OllamaClient.Result;
import com.lotto.common.entity.AiStatus;
import com.lotto.common.entity.BanditArm;
import com.lotto.common.entity.Draw;
import com.lotto.common.entity.DrawPickStats;
import com.lotto.common.entity.Pick;
import com.lotto.common.entity.Strategy;
import com.lotto.common.notify.CollectAlertService;
import com.lotto.common.notify.CollectAlertService.Notice;
import com.lotto.common.properties.AiProperties;
import com.lotto.common.properties.AiProperties.Defaults;
import com.lotto.common.properties.GameProperties.Pool;
import com.lotto.common.properties.GameProperties.Rule;
import com.lotto.common.properties.PickProperties;
import com.lotto.common.repository.AiStatusRepository;
import com.lotto.common.repository.DrawPickStatsRepository;
import com.lotto.common.repository.DrawRepository;
import com.lotto.common.repository.PickRepository;
import com.lotto.common.repository.StrategyRepository;
import com.lotto.common.service.BanditService.Selection;
import com.lotto.common.service.PickEngine.NumberHistory;
import com.lotto.common.service.PickEngine.PastDraw;
import com.lotto.common.service.PickEngine.Weights;

import static com.lotto.common.service.StatsService.RANDOM;
import static com.lotto.common.service.StatsService.WEIGHTED_AI;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.context.MessageSource;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class StrategyService {

    private static final byte AI_STATUS_ID = 1;
    private static final int HIT_RATE_SCALE = 6;
    static final int WEIGHT_SCALE = 3;

    private final AiProperties ai;
    private final PickProperties pickProperties;
    private final BanditService bandit;
    private final DrawScheduleService schedule;
    private final GameRuleService rules;
    private final PickEngine engine;
    private final DrawRepository draws;
    private final DrawPickStatsRepository stats;
    private final StrategyRepository strategies;
    private final PickRepository picks;
    private final AiStatusRepository aiStatuses;
    private final OllamaClient ollama;
    private final MessageSource messages;
    private final Clock clock;
    private final TransactionTemplate transaction;
    private final CollectAlertService alerts;
    private final SecureRandom random = new SecureRandom();

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Strategy prepareNext(final String game) {
        return prepareNext(game, false);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public synchronized Strategy prepareNext(final String game, final boolean refreshExplanation) {
        final LocalDate date = schedule.nextDrawDate(game);
        final Strategy existing = strategies.findByGameAndDrawDate(game, date).orElse(null);
        if (existing != null
                && (refreshExplanation
                || picks.countByStrategyIdAndAlgorithm(existing.getId(), WEIGHTED_AI) >= pickProperties.maxCount())) {
            return updateExplanation(existing, refreshExplanation);
        }

        final Rule rule = rules.ruleAt(game, date);
        final List<PastDraw> history = draws
                .findByGameAndDrawDateGreaterThanEqualAndDrawDateLessThanOrderByDrawDateDesc(game, rule.validFrom(), date)
                .stream()
                .map(draw -> new PastDraw(draw.getDrawDate(), new Numbers(draw.getMainNumbers(), draw.getExtraNumbers())))
                .toList();
        final long started = System.nanoTime();
        final RequestedStrategy requested = existing != null ? null : request(game, date, rule, history);
        final Prepared prepared = transaction.execute(status -> persist(game, date, history, requested, started));
        alerts.send(prepared.notice());
        return updateExplanation(prepared.strategy(), false);
    }

    private Strategy updateExplanation(final Strategy strategy, final boolean refreshExplanation) {
        if (!ai.enabled()) {
            return strategy;
        }
        final String game = strategy.getGame();
        final LocalDate date = strategy.getDrawDate();
        final String refreshed = refreshExplanation
                ? ollama.explain(strategy, rules.game(game).name(), rules.ruleAt(game, date)).orElse(null) : null;
        final String reason = refreshed == null ? strategy.getReason() : refreshed;
        if (reason == null || reason.isBlank()) {
            return strategy;
        }

        final String previousJa = refreshed == null ? strategy.getReasonJa() : null;
        final String previousEn = refreshed == null ? strategy.getReasonEn() : null;
        final String ja = translateMissing(game, date, Locale.JAPANESE, reason, previousJa);
        final String en = translateMissing(game, date, Locale.ENGLISH, reason, previousEn);
        if (refreshed == null && Objects.equals(previousJa, ja) && Objects.equals(previousEn, en)) {
            return strategy;
        }

        // 외부 호출이 끝난 뒤 현재 행을 다시 읽어 설명 필드만 갱신한다.
        return transaction.execute(status -> strategies.findById(strategy.getId())
                .filter(saved -> Objects.equals(saved.getReason(), strategy.getReason()))
                .map(saved -> {
                    saved.updateExplanation(reason, ja, en);
                    return saved;
                })
                .orElse(strategy));
    }

    private String translateMissing(final String game, final LocalDate date, final Locale language,
                                    final String reason, final String previous) {
        return previous != null && !previous.isBlank() ? previous
                : ollama.translate(game, date, language, reason).orElse(previous);
    }

    private RequestedStrategy request(
            final String game, final LocalDate date, final Rule rule, final List<PastDraw> history) {
        final Selection selection = bandit.select(game, date, rule, random);
        final double randomRate = (double) rule.main().count() / (rule.main().max() - rule.main().min() + 1);
        if (!ai.enabled()) {
            return new RequestedStrategy(applySelection(Result.fallback(Failure.DISABLED), selection, randomRate),
                    selection, randomRate);
        }
        final String template;
        try {
            template = ai.prompt().getContentAsString(StandardCharsets.UTF_8);
        } catch (final IOException error) {
            throw new IllegalStateException(error);
        }
        final String main = poolSummary(rule.main().min(), rule.main().max(), history, false);
        final String extra = rule.extra().pool() == Pool.SEPARATE
                ? poolSummary(rule.extra().min(), rule.extra().max(), history, true) : "-";
        final String prompt = String.format(Locale.ROOT, template, rules.game(game).name(),
                rule.main().count(), rule.main().min(), rule.main().max(),
                rule.extra().count(), rule.extra().min(), rule.extra().max(), rule.extra().pool(),
                history.size(), main, extra, feedback(game, date),
                selection == null ? "-" : armSummary(selection.arm()),
                selection == null ? "-" : selection.top().stream().map(this::armSummary)
                        .collect(Collectors.joining(" | ")),
                randomRate * 100, ai.bandit().refineWeightDelta(), ai.bandit().refineWindowDelta());
        final Result result = applySelection(ollama.recommend(game, date, prompt), selection, randomRate);
        return new RequestedStrategy(result, selection, randomRate);
    }

    private Result applySelection(final Result result, final Selection selection, final double randomRate) {
        if (selection == null) {
            return result;
        }
        final BanditArm arm = selection.arm();
        final Decision proposed = result.decision();
        if (result.failure() == null
                && withinWeightDelta(proposed.cold(), arm.getColdWeight())
                && withinWeightDelta(proposed.hot(), arm.getHotWeight())
                && Math.abs(proposed.window() - arm.getRecentWindow()) <= ai.bandit().refineWindowDelta()) {
            return result;
        }
        final String reason = messages.getMessage("ai.strategy.bandit",
                new Object[]{selection.replayedDraws(), arm.hitRate(), randomRate}, Locale.KOREAN);
        return new Result(new Decision(arm.getColdWeight(), arm.getHotWeight(), arm.getRecentWindow(), reason),
                result.failure(), result.totalMs(), result.loadMs(), result.evalCount());
    }

    private boolean withinWeightDelta(final BigDecimal proposed, final BigDecimal selected) {
        final BigDecimal rounded = proposed.setScale(WEIGHT_SCALE, RoundingMode.HALF_UP);
        return proposed.subtract(selected).abs().max(rounded.subtract(selected).abs())
                .compareTo(ai.bandit().refineWeightDelta()) <= 0;
    }

    private String armSummary(final BanditArm arm) {
        return String.format(Locale.ROOT, "%s/%s/%d %.2f%%", compact(arm.getColdWeight()),
                compact(arm.getHotWeight()), arm.getRecentWindow(), arm.hitRate() * 100);
    }

    private Prepared persist(final String game, final LocalDate date, final List<PastDraw> history,
                             final RequestedStrategy requested, final long started) {
        // 잠금은 저장 구간에만 잡아 배치가 겹쳐도 같은 회차 추천이 중복되지 않게 한다.
        final AiStatus aiStatus = aiStatuses.findAiStatusById(AI_STATUS_ID).orElseThrow();
        final LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        final Prepared prepared = strategies.findByGameAndDrawDate(game, date)
                .map(strategy -> new Prepared(strategy, null))
                .orElseGet(() -> saveStrategy(game, date, now, requested, aiStatus, started));
        final Strategy strategy = prepared.strategy();
        final int remaining = pickProperties.maxCount() - picks.countByStrategyIdAndAlgorithm(strategy.getId(),
                WEIGHTED_AI);
        if (remaining > 0) {
            final Weights weights = new Weights(strategy.getHotWeight().doubleValue(),
                    strategy.getColdWeight().doubleValue(), strategy.getRecentWindow());
            picks.saveAll(engine.weighted(game, date, remaining, history, weights, random).stream()
                    .map(numbers -> Pick.builder()
                            .game(game)
                            .drawDate(date)
                            .algorithm(WEIGHTED_AI)
                            .strategyId(strategy.getId())
                            .mainNumbers(numbers.main())
                            .extraNumbers(numbers.extra())
                            .createdAt(now)
                            .build())
                    .toList());
        }
        return prepared;
    }

    private Prepared saveStrategy(
            final String game, final LocalDate date, final LocalDateTime now, final RequestedStrategy requested,
            final AiStatus status, final long started) {
        final Result result = requested.result();
        final Selection selection = requested.selection();
        final Failure failure = result.failure();
        final Defaults defaults = ai.defaults();
        final Decision decision = result.decision() != null ? result.decision() : new Decision(
                defaults.coldWeight(), defaults.hotWeight(), defaults.recentWindow(), message("ai.strategy.default"));
        final Strategy strategy = strategies.save(Strategy.builder()
                .game(game)
                .drawDate(date)
                .coldWeight(decision.cold().setScale(WEIGHT_SCALE, RoundingMode.HALF_UP))
                .hotWeight(decision.hot().setScale(WEIGHT_SCALE, RoundingMode.HALF_UP))
                .recentWindow((short) decision.window())
                .reason(decision.reason())
                .model(failure == null ? ai.model() : defaults.model())
                .fallback(failure != null)
                .fallbackReason(failure == null ? null : failure.name())
                .replayDraws(selection == null ? null : Math.toIntExact(selection.replayedDraws()))
                .armHitRate(selection == null ? null : roundedHitRate(selection.arm().hitRate()))
                .randomHitRate(selection == null ? null : roundedHitRate(requested.randomRate()))
                .totalDurationMs(result.totalMs())
                .loadDurationMs(result.loadMs())
                .evalCount(result.evalCount())
                .createdAt(now)
                .build());
        Notice notice = null;
        if (failure == null) {
            status.recordSuccess(now);
        } else if (failure != Failure.DISABLED) {
            status.recordFailure(now, message("ai.error." + failure.name().toLowerCase(Locale.ROOT).replace('_', '-')));
            notice = alerts.aiFailure(game, status, now);
        }

        log.info("""

                [AI] 전략 결과
                  game                : {}
                  draw                : {}
                  elapsed             : {}ms
                  modelDuration       : {}ms
                  loadDuration        : {}ms
                  tokens              : {}
                  cold                : {}
                  hot                 : {}
                  window              : {}
                  fallback            : {}
                  reason              : {}
                  consecutiveFailures : {}""", game, date, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
                result.totalMs(), result.loadMs(), result.evalCount(), strategy.getColdWeight(), strategy.getHotWeight(),
                strategy.getRecentWindow(), strategy.isFallback(), failure, status.getConsecutiveFailures());
        return new Prepared(strategy, notice);
    }

    private BigDecimal roundedHitRate(final double rate) {
        return BigDecimal.valueOf(rate).setScale(HIT_RATE_SCALE, RoundingMode.HALF_UP);
    }

    private record RequestedStrategy(Result result, Selection selection, double randomRate) {
    }

    private record Prepared(Strategy strategy, Notice notice) {
    }

    private String message(final String key) {
        return messages.getMessage(key, null, Locale.KOREAN);
    }

    private String poolSummary(final int min, final int max, final List<PastDraw> history, final boolean extra) {
        if (history.isEmpty()) {
            return "-";
        }
        final NumberHistory counts = engine.numberHistory(min, max, history, history.size(), extra);
        return topNumbers(min, counts.appearances(), true) + " / " + topNumbers(min, counts.skipped(), false);
    }

    private String topNumbers(final int min, final int[] counts, final boolean omitZero) {
        return IntStream.range(0, counts.length)
                .filter(index -> !omitZero || counts[index] > 0)
                .boxed()
                .sorted(Comparator.<Integer>comparingInt(index -> counts[index]).reversed())
                .limit(ai.summaryTopNumbers())
                .map(index -> Integer.toString(min + index))
                .collect(Collectors.joining(","));
    }

    private String feedback(final String game, final LocalDate target) {
        final List<LocalDate> dates = draws.findByGameAndDrawDateLessThanAndGradedAtIsNotNullOrderByDrawDateDesc(
                        game, target, Limit.of(ai.feedbackDraws())).stream()
                .map(Draw::getDrawDate)
                .toList();
        if (dates.isEmpty()) {
            return "-";
        }

        final Map<LocalDate, Strategy> scored = strategies.findByGameAndDrawDateInAndScoredAtIsNotNull(game, dates)
                .stream()
                .collect(Collectors.toMap(Strategy::getDrawDate, Function.identity()));
        final Map<LocalDate, List<DrawPickStats>> randomStats =
                stats.findByGameAndDrawDateInAndAlgorithm(game, dates, RANDOM).stream()
                        .collect(Collectors.groupingBy(DrawPickStats::getDrawDate));
        return dates.stream()
                .map(date -> feedbackRow(date, scored.get(date), randomStats.getOrDefault(date, List.of())))
                .collect(Collectors.joining("\n"));
    }

    private String feedbackRow(final LocalDate date, final Strategy strategy, final List<DrawPickStats> rows) {
        final long count = rows.stream().mapToLong(DrawPickStats::getPickCount).sum();
        final String randomScore = count == 0 ? "-" : compact(StatsService.average(
                rows.stream().mapToLong(DrawPickStats::getMatchedMainSum).sum(), count)) + "/"
                + compact(StatsService.average(rows.stream().mapToLong(DrawPickStats::getMatchedExtraSum).sum(), count));
        final String aiScore = strategy == null ? "-,-" : compact(strategy.getColdWeight()) + "/"
                + compact(strategy.getHotWeight()) + "/" + strategy.getRecentWindow() + ","
                + compact(strategy.getScoreAvgMain()) + "/" + compact(strategy.getScoreAvgExtra()) + "/"
                + strategy.getScoreBestRank();
        return date + "," + aiScore + "," + randomScore;
    }

    private String compact(final BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }
}

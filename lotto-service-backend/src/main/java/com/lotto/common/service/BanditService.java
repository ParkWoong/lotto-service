package com.lotto.common.service;

import com.lotto.common.entity.BanditArm;
import com.lotto.common.entity.BanditState;
import com.lotto.common.entity.Draw;
import com.lotto.common.properties.AiProperties;
import com.lotto.common.properties.AiProperties.Bandit;
import com.lotto.common.properties.GameProperties.Pool;
import com.lotto.common.properties.GameProperties.Rule;
import com.lotto.common.repository.BanditArmRepository;
import com.lotto.common.repository.BanditStateRepository;
import com.lotto.common.repository.DrawRepository;
import com.lotto.common.service.PickEngine.NumberHistory;
import com.lotto.common.service.PickEngine.PastDraw;
import com.lotto.common.service.PickEngine.Weights;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.random.RandomGenerator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class BanditService {

    private final AiProperties ai;
    private final GameRuleService rules;
    private final PickEngine engine;
    private final DrawRepository draws;
    private final BanditArmRepository arms;
    private final BanditStateRepository states;
    private final TransactionTemplate transaction;
    private final Clock clock;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void replay(final String game) {
        final Bandit config = ai.bandit();
        if (!config.enabled()) {
            return;
        }
        final long started = System.nanoTime();
        final LocalDate today = LocalDate.now(clock.withZone(rules.game(game).timezone()));
        final Rule rule = rules.ruleAt(game, today);
        final Grid grid = grid(config);
        final String signature = grid.signature();
        final Snapshot snapshot = transaction.execute(status -> snapshot(game, rule, signature));
        final BanditState previous = snapshot.state();
        final LocalDate lastDraw = snapshot.reset() ? null : previous.getLastDrawDate();
        final LocalDate latest = draws.findFirstByGameAndGradedAtIsNotNullAndDrawDateBetweenOrderByDrawDateDesc(
                        game, rule.validFrom(), today)
                .map(Draw::getDrawDate).orElse(null);
        if (!snapshot.reset() && (latest == null || (lastDraw != null && !latest.isAfter(lastDraw)))) {
            return;
        }

        final LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
                .truncatedTo(ChronoUnit.MILLIS);
        final List<BanditArm> candidates = snapshot.reset() ? newArms(game, grid, now) : snapshot.arms();
        log.info("""

                [AI] 재생 시작
                  game       : {}
                  rule       : {}
                  after      : {}
                  through    : {}
                  candidates : {}""", game, rule.validFrom(), lastDraw, latest, candidates.size());
        final List<PastDraw> history = latest == null ? List.of() : draws
                .findByGameAndGradedAtIsNotNullAndDrawDateBetweenOrderByDrawDateDesc(game, rule.validFrom(), latest)
                .stream()
                .map(draw -> new PastDraw(draw.getDrawDate(), new Numbers(draw.getMainNumbers(), draw.getExtraNumbers())))
                .toList();
        int replayed = 0;
        for (int index = history.size() - 1; index >= 0; index--) {
            final PastDraw target = history.get(index);
            if (lastDraw == null || target.date().isAfter(lastDraw)) {
                final List<PastDraw> past = history.subList(index + 1, history.size());
                scoreDraw(rule, target, past, grid.windows(), candidates, config, now);
                replayed++;
                log.debug("[AI] game: {}, replay draw: {}", game, target.date());
            }
        }

        final BanditState next = new BanditState(game, rule.validFrom(), signature, latest, now);
        final boolean saved = Boolean.TRUE.equals(transaction.execute(status -> {
            // 계산 중 다른 배치가 진행한 체크포인트는 덮어쓰지 않는다.
            final BanditState current = states.findBanditStateByGame(game).orElse(null);
            if (!sameCheckpoint(current, previous)) {
                return false;
            }
            if (snapshot.reset()) {
                arms.deleteByGame(game);
                arms.flush();
            }
            arms.saveAll(candidates);
            states.save(next);
            return true;
        }));
        final BanditArm best = candidates.stream().max(Comparator.comparingDouble(BanditArm::hitRate)).orElse(null);
        log.info("""

                [AI] 재생 결과
                  game       : {}
                  draws      : {}
                  candidates : {}
                  elapsed    : {}ms
                  best       : {}
                  hitRate    : {}
                  saved      : {}""", game, replayed, candidates.size(),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
                best == null ? null : List.of(best.getColdWeight(), best.getHotWeight(), best.getRecentWindow()),
                best == null ? null : best.hitRate(), saved);
    }

    public Selection select(final String game, final LocalDate target, final Rule rule, final RandomGenerator random) {
        final Bandit config = ai.bandit();
        if (!config.enabled()) {
            return null;
        }
        final String signature = grid(config).signature();
        final List<BanditArm> candidates = transaction.execute(status -> {
            final BanditState state = states.findBanditStateByGame(game).orElse(null);
            if (state == null || !rule.validFrom().equals(state.getRuleValidFrom())
                    || !signature.equals(state.getGridSignature())
                    || state.getLastDrawDate() == null || !state.getLastDrawDate().isBefore(target)) {
                return List.of();
            }
            return arms.findByGameOrderByColdWeightAscHotWeightAscRecentWindowAsc(game).stream()
                    .filter(arm -> arm.trials() > 0)
                    .toList();
        });
        BanditArm selected = null;
        double bestSample = -1;
        for (final BanditArm candidate : candidates) {
            final double hit = gamma(1.0 + candidate.getHits(), random);
            final double miss = gamma(1.0 + candidate.getMisses(), random);
            final double sample = hit / (hit + miss);
            if (sample > bestSample) {
                bestSample = sample;
                selected = candidate;
            }
        }
        if (selected == null) {
            return null;
        }
        final List<BanditArm> top = candidates.stream()
                .sorted(Comparator.comparingDouble(BanditArm::hitRate).reversed())
                .limit(config.summaryArms())
                .toList();
        final long replayed = selected.trials() / ((long) config.setsPerDraw() * rule.main().count());
        return new Selection(selected, top, replayed);
    }

    private Snapshot snapshot(final String game, final Rule rule, final String signature) {
        final BanditState state = states.findBanditStateByGame(game).orElse(null);
        final boolean reset = state == null || !rule.validFrom().equals(state.getRuleValidFrom())
                || !signature.equals(state.getGridSignature());
        return new Snapshot(state, reset,
                reset ? List.of() : arms.findByGameOrderByColdWeightAscHotWeightAscRecentWindowAsc(game));
    }

    private boolean sameCheckpoint(final BanditState current, final BanditState previous) {
        if (current == null || previous == null) {
            return current == previous;
        }
        return current.getRuleValidFrom().equals(previous.getRuleValidFrom())
                && current.getGridSignature().equals(previous.getGridSignature())
                && Objects.equals(current.getLastDrawDate(), previous.getLastDrawDate())
                && current.getUpdatedAt().equals(previous.getUpdatedAt());
    }

    private Grid grid(final Bandit config) {
        final List<BigDecimal> cold = gridWeights(config.coldWeights());
        final List<BigDecimal> hot = gridWeights(config.hotWeights());
        final List<Integer> windows = config.windows().stream().distinct().sorted().toList();
        if (config.setsPerDraw() < 1 || windows.stream().anyMatch(window ->
                window < ai.bounds().minWindow() || window > ai.bounds().maxWindow()
                        || window > Short.MAX_VALUE)) {
            throw new IllegalArgumentException();
        }
        return new Grid(cold, hot, windows, signature(cold, hot, windows, config));
    }

    private List<BigDecimal> gridWeights(final List<BigDecimal> weights) {
        if (weights.stream().anyMatch(weight -> weight.compareTo(ai.bounds().minWeight()) < 0
                || weight.compareTo(ai.bounds().maxWeight()) > 0)) {
            throw new IllegalArgumentException();
        }
        return weights.stream()
                .map(weight -> weight.setScale(StrategyService.WEIGHT_SCALE, RoundingMode.UNNECESSARY))
                .distinct()
                .sorted()
                .toList();
    }

    private String signature(final List<BigDecimal> cold, final List<BigDecimal> hot,
                             final List<Integer> windows, final Bandit config) {
        final String input = List.of(cold, hot, windows, config.seed(), config.setsPerDraw()).toString();
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (final NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private List<BanditArm> newArms(final String game, final Grid grid, final LocalDateTime now) {
        final List<BanditArm> candidates = new ArrayList<>();
        for (final BigDecimal coldWeight : grid.cold()) {
            for (final BigDecimal hotWeight : grid.hot()) {
                for (final int window : grid.windows()) {
                    candidates.add(new BanditArm(game, coldWeight, hotWeight, (short) window, now));
                }
            }
        }
        return candidates;
    }

    private void scoreDraw(final Rule rule, final PastDraw target, final List<PastDraw> past,
                           final List<Integer> windows, final List<BanditArm> candidates, final Bandit config,
                           final LocalDateTime now) {
        if (candidates.isEmpty()) {
            return;
        }
        final Map<Integer, NumberHistory> main = histories(rule.main().min(), rule.main().max(), past, windows, false);
        final Map<Integer, NumberHistory> extra = rule.extra().pool() == Pool.SEPARATE
                ? histories(rule.extra().min(), rule.extra().max(), past, windows, true) : Map.of();
        // 날짜별 시드는 한 번에 재생할 때와 이어서 재생할 때 같은 세트를 만든다.
        final RandomGenerator random = new Random(config.seed() ^ target.date().toEpochDay());
        final Set<Integer> winning = Set.copyOf(target.numbers().main());
        final long trials = (long) config.setsPerDraw() * rule.main().count();
        for (final BanditArm arm : candidates) {
            final Weights weights = new Weights(arm.getHotWeight().doubleValue(), arm.getColdWeight().doubleValue(),
                    arm.getRecentWindow());
            long hits = 0;
            for (final Numbers pick : engine.weighted(rule, config.setsPerDraw(), weights,
                    main.get(weights.window()), extra.get(weights.window()), random)) {
                // 추가번호는 실제 생성 엔진과 같이 뽑지만 L2 적중 수에는 반영하지 않는다.
                for (final int number : pick.main()) {
                    if (winning.contains(number)) {
                        hits++;
                    }
                }
            }
            arm.record(hits, trials - hits, now);
        }
    }

    private Map<Integer, NumberHistory> histories(final int min, final int max, final List<PastDraw> past,
                                                  final List<Integer> windows, final boolean extra) {
        final int largest = windows.get(windows.size() - 1);
        final NumberHistory full = engine.numberHistory(min, max, past, largest, extra);
        final Map<Integer, NumberHistory> counts = new HashMap<>();
        counts.put(largest, full);
        for (final int window : windows.subList(0, windows.size() - 1)) {
            final NumberHistory recent = engine.numberHistory(min, max,
                    past.subList(0, Math.min(past.size(), window)), window, extra);
            counts.put(window, new NumberHistory(recent.appearances(), full.skipped()));
        }
        return counts;
    }

    // Marsaglia–Tsang, shape >= 1. 두 독립 감마 표본의 비율로 베타 표본을 만든다.
    private double gamma(final double shape, final RandomGenerator random) {
        final double d = shape - 1.0 / 3;
        final double c = 1 / Math.sqrt(9 * d);
        while (true) {
            final double normal = random.nextGaussian();
            final double root = 1 + c * normal;
            if (root > 0) {
                final double cube = root * root * root;
                if (Math.log(random.nextDouble()) < normal * normal / 2 + d * (1 - cube + Math.log(cube))) {
                    return d * cube;
                }
            }
        }
    }

    public record Selection(BanditArm arm, List<BanditArm> top, long replayedDraws) {
    }

    private record Grid(List<BigDecimal> cold, List<BigDecimal> hot, List<Integer> windows, String signature) {
    }

    private record Snapshot(BanditState state, boolean reset, List<BanditArm> arms) {
    }
}

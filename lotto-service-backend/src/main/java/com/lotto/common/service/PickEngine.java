package com.lotto.common.service;

import com.lotto.common.properties.GameProperties.Game;
import com.lotto.common.properties.GameProperties.Pool;
import com.lotto.common.properties.GameProperties.Rule;
import com.lotto.common.properties.PickProperties;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PickEngine {

    private final GameRuleService rules;
    private final PickProperties properties;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    public List<Numbers> random(final String gameKey, final LocalDate drawDate, final int count) {
        validateCount(count);
        final Rule rule = rules.ruleAt(gameKey, drawDate);
        return IntStream.range(0, count)
                .mapToObj(index -> uniformPick(rule, secureRandom))
                .toList();
    }

    public List<Numbers> seeded(
            final String gameKey, final LocalDate drawDate, final LocalDate birthday, final int count) {
        validateCount(count);
        final Game game = rules.game(gameKey);
        if (birthday == null || birthday.isAfter(LocalDate.now(clock.withZone(game.timezone())))) {
            throw new IllegalArgumentException();
        }

        return seededPicks(gameKey, drawDate, birthday.toString(), count);
    }

    public List<Numbers> nameSeeded(final String gameKey, final LocalDate drawDate, final String name, final int count) {
        validateCount(count);
        if (name == null) {
            throw new IllegalArgumentException();
        }
        final String normalized = Normalizer.normalize(name.strip(), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        if (normalized.isBlank() || normalized.codePointCount(0, normalized.length()) > properties.nameMaxLength()) {
            throw new IllegalArgumentException();
        }
        return seededPicks(gameKey, drawDate, normalized, count);
    }

    private List<Numbers> seededPicks(
            final String gameKey, final LocalDate drawDate, final String seed, final int count) {
        final Rule rule = rules.ruleAt(gameKey, drawDate);
        return IntStream.rangeClosed(1, count)
                .mapToObj(setNumber -> uniformPick(rule,
                        seededRandom(gameKey + ":" + drawDate + ":" + seed + ":" + setNumber)))
                .toList();
    }

    public List<Numbers> weighted(
            final String gameKey, final LocalDate drawDate, final int count, final List<PastDraw> pastDraws,
            final Weights strategy, final RandomGenerator random) {
        validateCount(count);
        final Rule rule = rules.ruleAt(gameKey, drawDate);
        final List<PastDraw> history = pastDraws.stream()
                .filter(draw -> !draw.date().isBefore(rule.validFrom()) && draw.date().isBefore(drawDate))
                .sorted(Comparator.comparing(PastDraw::date).reversed())
                .toList();

        return weighted(rule, count, strategy,
                numberHistory(rule.main().min(), rule.main().max(), history, strategy.window(), false),
                rule.extra().pool() == Pool.SEPARATE
                        ? numberHistory(rule.extra().min(), rule.extra().max(), history, strategy.window(), true) : null,
                random);
    }

    List<Numbers> weighted(
            final Rule rule, final int count, final Weights strategy, final NumberHistory mainHistory,
            final NumberHistory extraHistory, final RandomGenerator random) {
        final double[] main = weights(mainHistory, strategy);
        final double[] extra = extraHistory == null ? null : weights(extraHistory, strategy);
        return IntStream.range(0, count)
                .mapToObj(index -> new Numbers(
                        weightedPool(rule.main().min(), rule.main().count(), main, random),
                        extra == null ? List.of() : weightedPool(rule.extra().min(), rule.extra().count(), extra, random)))
                .toList();
    }

    private void validateCount(final int count) {
        if (count < 1 || count > properties.maxCount()) {
            throw new IllegalArgumentException();
        }
    }

    private Random seededRandom(final String input) {
        try {
            final byte[] hash = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            // Random의 알고리즘은 Java 명세로 고정되어 있다.
            return new Random(ByteBuffer.wrap(hash).getLong());
        } catch (final NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private Numbers uniformPick(final Rule rule, final RandomGenerator random) {
        return new Numbers(
                uniformPool(rule.main().min(), rule.main().max(), rule.main().count(), random),
                rule.extra().pool() == Pool.SAME ? List.of()
                        : uniformPool(rule.extra().min(), rule.extra().max(), rule.extra().count(), random));
    }

    private List<Integer> uniformPool(final int min, final int max, final int count, final RandomGenerator random) {
        final int[] numbers = IntStream.rangeClosed(min, max).toArray();
        for (int i = 0; i < count; i++) {
            final int chosen = i + random.nextInt(numbers.length - i);
            final int number = numbers[chosen];
            numbers[chosen] = numbers[i];
            numbers[i] = number;
        }
        return Arrays.stream(numbers, 0, count)
                .sorted()
                .boxed()
                .toList();
    }

    private double[] weights(final NumberHistory counts, final Weights strategy) {
        final int[] appearances = counts.appearances();
        final int[] skipped = counts.skipped();
        final double maxAppearances = Math.max(1, Arrays.stream(appearances).max().orElseThrow());
        final double maxSkipped = Math.max(1, Arrays.stream(skipped).max().orElseThrow());
        final double[] weights = new double[appearances.length];
        for (int i = 0; i < weights.length; i++) {
            weights[i] = 1 + strategy.hotWeight() * (appearances[i] / maxAppearances)
                    + strategy.coldWeight() * (skipped[i] / maxSkipped);
        }
        return weights;
    }

    NumberHistory numberHistory(
            final int min, final int max, final List<PastDraw> history, final int window, final boolean extra) {
        final int[] appearances = new int[max - min + 1];
        final int[] skipped = new int[appearances.length];
        Arrays.fill(skipped, history.size());

        for (int i = 0; i < history.size(); i++) {
            final Numbers numbers = history.get(i).numbers();
            for (final int number : extra ? numbers.extra() : numbers.main()) {
                final int index = number - min;
                if (index < 0 || index >= appearances.length) {
                    throw new IllegalArgumentException();
                }
                skipped[index] = Math.min(skipped[index], i);
                if (i < window) {
                    appearances[index]++;
                }
            }
        }

        return new NumberHistory(appearances, skipped);
    }

    private List<Integer> weightedPool(
            final int min, final int count, final double[] weights, final RandomGenerator random) {
        final double[] remaining = weights.clone();
        final List<Integer> selected = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            double total = 0;
            for (final double weight : remaining) {
                total += weight;
            }
            final double target = random.nextDouble(total);
            double cumulative = 0;
            for (int index = 0; index < remaining.length; index++) {
                cumulative += remaining[index];
                if (target < cumulative) {
                    selected.add(min + index);
                    remaining[index] = 0;
                    break;
                }
            }
        }
        selected.sort(Comparator.naturalOrder());
        return selected;
    }

    record NumberHistory(int[] appearances, int[] skipped) {
    }

    public record PastDraw(LocalDate date, Numbers numbers) {
    }

    public record Weights(double hotWeight, double coldWeight, int window) {

        public Weights {
            if (!Double.isFinite(hotWeight) || !Double.isFinite(coldWeight)
                    || hotWeight < 0 || coldWeight < 0 || window < 1) {
                throw new IllegalArgumentException();
            }
        }
    }
}

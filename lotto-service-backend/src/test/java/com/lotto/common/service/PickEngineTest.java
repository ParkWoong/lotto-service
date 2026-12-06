package com.lotto.common.service;

import com.lotto.common.properties.PickProperties;
import com.lotto.common.service.PickEngine.PastDraw;
import com.lotto.common.service.PickEngine.Weights;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PickEngineTest {

    private static final LocalDate DRAW_DATE = LocalDate.parse("2026-12-07");
    private static final LocalDate BIRTHDAY = LocalDate.parse("1990-05-17");
    private static final int MAX_COUNT = 5;

    private final Clock clock = GameFixtures.clockAt("2026-12-07T00:00:00Z");
    private final GameRuleService rules = GameFixtures.rules(clock);
    private final PickEngine engine = new PickEngine(rules, new PickProperties(MAX_COUNT, 20), clock);

    @ParameterizedTest
    @CsvSource({
            "loto6, 6, 43, 0, 43",
            "loto7, 7, 37, 0, 37",
            "powerball, 5, 69, 1, 26",
            "megamillions, 5, 70, 1, 24"
    })
    void generatesSortedUniqueNumbersInEachPool(
            final String game, final int mainCount, final int mainMax, final int extraCount, final int extraMax) {
        final List<List<Numbers>> batches = List.of(
                engine.random(game, DRAW_DATE, MAX_COUNT),
                engine.seeded(game, DRAW_DATE, BIRTHDAY, MAX_COUNT),
                engine.nameSeeded(game, DRAW_DATE, "홍길동", MAX_COUNT),
                engine.weighted(game, DRAW_DATE, MAX_COUNT, List.of(), new Weights(2, 1, 5), new Random(42)));

        for (final List<Numbers> picks : batches) {
            assertEquals(MAX_COUNT, picks.size());
            for (final Numbers pick : picks) {
                assertPool(pick.main(), mainCount, mainMax);
                assertPool(pick.extra(), extraCount, extraMax);
            }
        }
    }

    @Test
    void seededPicksAreStableBySetNumber() {
        final List<Numbers> picks = engine.seeded("powerball", DRAW_DATE, BIRTHDAY, 2);

        assertEquals(List.of(
                new Numbers(List.of(5, 6, 35, 53, 60), List.of(3)),
                new Numbers(List.of(9, 17, 45, 60, 65), List.of(24))), picks);
        assertEquals(picks, new PickEngine(rules, new PickProperties(MAX_COUNT, 20), clock)
                .seeded("powerball", DRAW_DATE, BIRTHDAY, 2));
        assertEquals(List.of(picks.get(0)), engine.seeded("powerball", DRAW_DATE, BIRTHDAY, 1));
        assertNotEquals(picks.get(0), picks.get(1));
    }

    @Test
    void normalizesNamesAndIncludesDrawDateInSeed() {
        final List<Numbers> korean = engine.nameSeeded("loto6", DRAW_DATE, "홍길동", MAX_COUNT);
        assertEquals(korean, engine.nameSeeded("loto6", DRAW_DATE, " 홍길동 ", MAX_COUNT));
        assertEquals(korean, engine.nameSeeded("loto6", DRAW_DATE, "홍길동", MAX_COUNT));
        assertNotEquals(korean, engine.nameSeeded("loto6", DRAW_DATE.plusDays(3), "홍길동", MAX_COUNT));

        final List<Numbers> latin = engine.nameSeeded("powerball", DRAW_DATE, "ABC", MAX_COUNT);
        assertEquals(latin, engine.nameSeeded("powerball", DRAW_DATE, "abc", MAX_COUNT));
        assertEquals(latin, engine.nameSeeded("powerball", DRAW_DATE, "ＡＢＣ", MAX_COUNT));
        assertEquals(1, engine.nameSeeded("loto6", DRAW_DATE, "😀".repeat(20), 1).size());
        assertThrows(IllegalArgumentException.class,
                () -> engine.nameSeeded("loto6", DRAW_DATE, "😀".repeat(21), 1));
    }

    @Test
    void rejectsCountsOutsideTheConfiguredRangeAndMissingOrFutureBirthdays() {
        final PickEngine limited = new PickEngine(rules, new PickProperties(2, 20), clock);

        assertEquals(2, limited.random("loto6", DRAW_DATE, 2).size());
        assertThrows(IllegalArgumentException.class, () -> limited.random("loto6", DRAW_DATE, 0));
        assertThrows(IllegalArgumentException.class, () -> limited.seeded("loto6", DRAW_DATE, BIRTHDAY, 3));
        assertThrows(IllegalArgumentException.class,
                () -> limited.weighted("loto6", DRAW_DATE, 3, List.of(), new Weights(1, 1, 2), new Random(42)));
        assertThrows(IllegalArgumentException.class, () -> limited.seeded("loto6", DRAW_DATE, null, 1));
        assertThrows(IllegalArgumentException.class, () -> limited.seeded("powerball", DRAW_DATE, DRAW_DATE, 1));
        assertEquals(1, limited.seeded("loto6", DRAW_DATE, DRAW_DATE, 1).size());
    }

    @Test
    void boostedNumbersAppearMoreOftenWithAFixedRandomSeed() {
        final List<PastDraw> history = List.of(pastDraw("2026-12-05", 7), pastDraw("2026-12-02", 7));
        final int[] hot = extraFrequencies(history, new Weights(4, 0, 2));
        final int[] cold = extraFrequencies(history, new Weights(0, 4, 2));

        assertTrue(hot[7] > hot[8]);
        assertTrue(cold[8] > cold[7]);
    }

    @Test
    void ignoresDrawsOutsideTheTargetEraAndDrawsOnOrAfterTheTargetDate() {
        final PastDraw recent = pastDraw("2026-12-05", 7);
        final PastDraw older = pastDraw("2026-12-02", 8);
        final List<PastDraw> mixed = new ArrayList<>(List.of(
                older, pastDraw("2015-10-06", 35), pastDraw("2026-12-07", 9), recent, pastDraw("2026-12-09", 10)));
        final Weights strategy = new Weights(2, 1, 2);
        final List<Numbers> expected = engine.weighted(
                "powerball", DRAW_DATE, MAX_COUNT, List.of(recent, older), strategy, new Random(42));

        assertEquals(expected, engine.weighted("powerball", DRAW_DATE, MAX_COUNT, mixed, strategy, new Random(42)));
    }

    private void assertPool(final List<Integer> numbers, final int count, final int max) {
        assertEquals(count, numbers.size());
        assertEquals(numbers, numbers.stream().distinct().sorted().toList());
        assertTrue(numbers.stream().allMatch(number -> number >= 1 && number <= max));
    }

    private PastDraw pastDraw(final String date, final int extra) {
        return new PastDraw(LocalDate.parse(date), new Numbers(List.of(1, 2, 3, 4, 5), List.of(extra)));
    }

    private int[] extraFrequencies(final List<PastDraw> history, final Weights strategy) {
        final Random random = new Random(42);
        final int[] frequencies = new int[rules.ruleAt("powerball", DRAW_DATE).extra().max() + 1];
        for (int i = 0; i < 400; i++) {
            for (final Numbers pick : engine.weighted("powerball", DRAW_DATE, MAX_COUNT, history, strategy, random)) {
                frequencies[pick.extra().get(0)]++;
            }
        }
        return frequencies;
    }
}

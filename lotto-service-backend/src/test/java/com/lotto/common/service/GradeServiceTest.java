package com.lotto.common.service;

import com.lotto.common.properties.GameProperties.Rule;
import com.lotto.common.service.GradeService.Grade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class GradeServiceTest {

    private final GameRuleService rules = GameFixtures.rules(GameFixtures.clockAt("2026-12-07T00:00:00Z"));
    private final GradeService service = new GradeService();

    @ParameterizedTest
    @CsvSource({
            "'1 2 3 4 5 6', 1, 6, 0",
            "'1 2 3 4 5 7', 2, 5, 1",
            "'1 2 3 4 5 8', 3, 5, 0",
            "'1 2 3 4 7 8', 4, 4, 1",
            "'1 2 3 8 9 10', 5, 3, 0",
            "'1 2 7 8 9 10', 0, 2, 1"
    })
    void gradesLoto6(final String main, final int rank, final int matchedMain, final int matchedExtra) {
        final List<Integer> numbers = Arrays.stream(main.split(" "))
                .map(Integer::valueOf)
                .toList();
        final Numbers draw = new Numbers(List.of(1, 2, 3, 4, 5, 6), List.of(7));

        assertEquals(new Grade(rank, matchedMain, matchedExtra),
                service.grade(rules.currentRule("loto6"), new Numbers(numbers, List.of()), draw));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void gradesLoto7SixthPrizeWithEitherBonusCount(final int matchedExtra) {
        final Numbers draw = new Numbers(List.of(1, 2, 3, 4, 5, 6, 7), List.of(8, 9));
        final Numbers pick = new Numbers(List.of(1, 2, 3, 8, matchedExtra == 2 ? 9 : 10, 11, 12), List.of());

        assertEquals(new Grade(6, 3, matchedExtra), service.grade(rules.currentRule("loto7"), pick, draw));
    }

    @Test
    void gradesPowerballExtraSeparatelyEvenWhenItAppearsInMain() {
        final Rule rule = rules.currentRule("powerball");
        final Numbers draw = new Numbers(List.of(1, 2, 3, 4, 5), List.of(1));
        assertEquals(new Grade(9, 0, 1),
                service.grade(rule, new Numbers(List.of(6, 7, 8, 9, 10), List.of(1)), draw));
        assertEquals(new Grade(0, 1, 0),
                service.grade(rule, new Numbers(List.of(1, 7, 8, 9, 10), List.of(2)), draw));
    }

    @Test
    void rejectsRulesWithoutDivisionsAndInvalidNumbers() {
        final Rule historical = rules.ruleAt("powerball", LocalDate.parse("2010-02-03"));
        final Numbers draw = new Numbers(List.of(1, 2, 3, 4, 5), List.of(1));
        assertThrows(IllegalArgumentException.class, () -> service.grade(historical, draw, draw));
        assertThrows(IllegalArgumentException.class, () -> service.grade(rules.currentRule("powerball"),
                new Numbers(List.of(1, 1, 2, 3, 4), List.of(1)), draw));
        final Rule samePool = rules.currentRule("loto6");
        assertThrows(IllegalArgumentException.class, () -> service.grade(samePool,
                new Numbers(List.of(1, 2, 3, 4, 5, 6), List.of()),
                new Numbers(List.of(1, 2, 3, 4, 5, 6), List.of(6))));
    }
}

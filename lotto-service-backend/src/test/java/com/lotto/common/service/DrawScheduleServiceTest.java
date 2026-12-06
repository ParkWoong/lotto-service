package com.lotto.common.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DrawScheduleServiceTest {

    @ParameterizedTest
    @CsvSource({
            "loto6, 2026-12-07T09:44:59Z, 2026-12-07",
            "loto6, 2026-12-07T09:45:00Z, 2026-12-10",
            "loto6, 2026-12-07T09:45:01Z, 2026-12-10",
            "loto6, 2026-12-11T00:00:00Z, 2026-12-14",
            "powerball, 2026-03-08T03:58:59Z, 2026-03-07",
            "powerball, 2026-03-08T03:59:01Z, 2026-03-09",
            "powerball, 2026-03-10T02:58:59Z, 2026-03-09",
            "powerball, 2026-03-10T02:59:01Z, 2026-03-11"
    })
    void selectsTheFirstDrawStrictlyAfterNow(final String game, final String now, final LocalDate expected) {
        final Clock clock = GameFixtures.clockAt(now);
        final DrawScheduleService schedule = new DrawScheduleService(GameFixtures.rules(clock), clock);

        assertEquals(expected, schedule.nextDrawDate(game));
    }

    @ParameterizedTest
    @CsvSource({
            "loto6, 2026-12-07T09:44:59Z, 2026-12-03",
            "loto6, 2026-12-07T09:45:00Z, 2026-12-07",
            "powerball, 2026-03-10T02:58:59Z, 2026-03-07",
            "powerball, 2026-03-10T02:59:00Z, 2026-03-09"
    })
    void selectsTheLatestDrawAtOrBeforeTheGraceAdjustedCutoff(
            final String game, final String cutoff, final LocalDate expected) {
        final Clock clock = GameFixtures.clockAt(cutoff);
        final DrawScheduleService schedule = new DrawScheduleService(GameFixtures.rules(clock), clock);

        assertEquals(expected, schedule.latestDueDrawAt(game, Instant.parse(cutoff)).toLocalDate());
    }
}

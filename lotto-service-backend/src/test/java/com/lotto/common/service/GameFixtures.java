package com.lotto.common.service;

import com.lotto.common.properties.GameProperties;
import com.lotto.common.properties.GameProperties.ExtraRange;
import com.lotto.common.properties.GameProperties.Game;
import com.lotto.common.properties.GameProperties.NumberRange;
import com.lotto.common.properties.GameProperties.Pool;
import com.lotto.common.properties.GameProperties.Rule;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

final class GameFixtures {

    private GameFixtures() {
    }

    static Clock clockAt(final String instant) {
        return Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
    }

    static GameRuleService rules(final Clock clock) {
        final List<List<Integer>> separatePoolDivisions = List.of(
                List.of(5, 1), List.of(5, 0), List.of(4, 1), List.of(4, 0), List.of(3, 1),
                List.of(3, 0), List.of(2, 1), List.of(1, 1), List.of(0, 1));
        return new GameRuleService(new GameProperties(Map.of(
                "loto6", new Game("japan", "ロト6", ZoneId.of("Asia/Tokyo"),
                        List.of(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), LocalTime.of(18, 45),
                        List.of(rule("2000-10-05", 43, 6, 43, 1, Pool.SAME,
                                List.of(List.of(6, 0), List.of(5, 1), List.of(5, 0), List.of(4, 0), List.of(3, 0)))),
                        List.of()),
                "loto7", new Game("japan", "ロト7", ZoneId.of("Asia/Tokyo"),
                        List.of(DayOfWeek.FRIDAY), LocalTime.of(18, 45),
                        List.of(rule("2013-04-05", 37, 7, 37, 2, Pool.SAME,
                                List.of(List.of(7, 0), List.of(6, 1), List.of(6, 0),
                                        List.of(5, 0), List.of(4, 0), List.of(3, 1)))),
                        List.of()),
                "powerball", new Game("usa", "Powerball", ZoneId.of("America/New_York"),
                        List.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY), LocalTime.of(22, 59),
                        List.of(rule("2010-01-01", 59, 5, 39, 1, Pool.SEPARATE, null),
                                rule("2012-01-15", 59, 5, 35, 1, Pool.SEPARATE, null),
                                rule("2015-10-07", 69, 5, 26, 1, Pool.SEPARATE, separatePoolDivisions)),
                        List.of()),
                "megamillions", new Game("usa", "Mega Millions", ZoneId.of("America/New_York"),
                        List.of(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY), LocalTime.of(23, 0),
                        List.of(rule("2025-04-08", 70, 5, 24, 1, Pool.SEPARATE, separatePoolDivisions)),
                        List.of()))), clock);
    }

    private static Rule rule(
            final String validFrom, final int mainMax, final int mainCount, final int extraMax,
            final int extraCount, final Pool pool, final List<List<Integer>> divisions) {
        return new Rule(LocalDate.parse(validFrom), new NumberRange(1, mainMax, mainCount),
                new ExtraRange(1, extraMax, extraCount, pool), divisions);
    }
}

package com.lotto.common.service;

import com.lotto.common.properties.GameProperties.Rule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class GameRuleServiceTest {

    private final GameRuleService rules = GameFixtures.rules(GameFixtures.clockAt("2026-12-07T00:00:00Z"));

    @Test
    void resolvesHistoricalRulesAtInclusiveBoundaries() {
        final Rule first = rules.ruleAt("powerball", LocalDate.parse("2012-01-14"));
        final Rule second = rules.ruleAt("powerball", LocalDate.parse("2012-01-15"));
        final Rule current = rules.ruleAt("powerball", LocalDate.parse("2015-10-07"));

        assertEquals(39, first.extra().max());
        assertEquals(35, second.extra().max());
        assertNull(second.divisions());
        assertEquals(26, current.extra().max());
        assertEquals(current, rules.currentRule("powerball"));
    }

    @Test
    void usesTheGameLocalDateForTheCurrentRule() {
        final GameRuleService before = GameFixtures.rules(GameFixtures.clockAt("2015-10-07T03:59:59Z"));
        final GameRuleService after = GameFixtures.rules(GameFixtures.clockAt("2015-10-07T04:00:00Z"));
        assertEquals(35, before.currentRule("powerball").extra().max());
        assertEquals(26, after.currentRule("powerball").extra().max());
    }

    @Test
    void rejectsAnUnknownGameOrDateBeforeTheFirstEra() {
        assertThrows(IllegalArgumentException.class, () -> rules.currentRule("unknown"));
        assertThrows(IllegalArgumentException.class,
                () -> rules.ruleAt("powerball", LocalDate.parse("2009-12-31")));
    }
}

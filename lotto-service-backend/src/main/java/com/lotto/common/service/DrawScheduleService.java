package com.lotto.common.service;

import com.lotto.common.properties.GameProperties.Game;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DrawScheduleService {

    private final GameRuleService rules;
    private final Clock clock;

    public LocalDate nextDrawDate(final String gameKey) {
        return nextDrawAt(gameKey).toLocalDate();
    }

    public ZonedDateTime nextDrawAt(final String gameKey) {
        return scheduledAt(rules.game(gameKey), clock.instant(), true);
    }

    public ZonedDateTime latestDueDrawAt(final String gameKey, final Instant cutoff) {
        return scheduledAt(rules.game(gameKey), cutoff, false);
    }

    private ZonedDateTime scheduledAt(final Game game, final Instant reference, final boolean next) {
        ZonedDateTime draw = reference.atZone(game.timezone()).toLocalDate()
                .atTime(game.drawTime()).atZone(game.timezone());
        while (!game.drawDays().contains(draw.getDayOfWeek())
                || draw.toInstant().isAfter(reference) != next) {
            final LocalDate date = draw.toLocalDate().plusDays(next ? 1 : -1);
            draw = date.atTime(game.drawTime()).atZone(game.timezone());
        }
        return draw;
    }
}

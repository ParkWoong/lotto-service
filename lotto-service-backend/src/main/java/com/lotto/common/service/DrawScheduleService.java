package com.lotto.common.service;

import com.lotto.common.properties.GameProperties.Game;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DrawScheduleService {

    private final GameRuleService rules;
    private final Clock clock;

    public LocalDate nextDrawDate(final String gameKey) {
        final Game game = rules.game(gameKey);
        final Instant now = clock.instant();
        LocalDate date = now.atZone(game.timezone()).toLocalDate();
        while (!game.drawDays().contains(date.getDayOfWeek())
                || !date.atTime(game.drawTime()).atZone(game.timezone()).toInstant().isAfter(now)) {
            date = date.plusDays(1);
        }
        return date;
    }
}

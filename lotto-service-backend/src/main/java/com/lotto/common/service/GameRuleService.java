package com.lotto.common.service;

import com.lotto.common.properties.GameProperties;
import com.lotto.common.properties.GameProperties.Game;
import com.lotto.common.properties.GameProperties.Rule;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GameRuleService {

    private final GameProperties properties;
    private final Clock clock;

    public Game game(final String gameKey) {
        final Game game = properties.games().get(gameKey);
        if (game == null) {
            throw new IllegalArgumentException();
        }
        return game;
    }

    public Rule ruleAt(final String gameKey, final LocalDate drawDate) {
        return ruleAt(game(gameKey), drawDate);
    }

    public Rule currentRule(final String gameKey) {
        final Game game = game(gameKey);
        return ruleAt(game, LocalDate.now(clock.withZone(game.timezone())));
    }

    Rule ruleAt(final Game game, final LocalDate date) {
        return game.rules().stream()
                .filter(rule -> !rule.validFrom().isAfter(date))
                .max(Comparator.comparing(Rule::validFrom))
                .orElseThrow(IllegalArgumentException::new);
    }
}

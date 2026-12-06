package com.lotto.common.properties;

import java.net.URI;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Validated
@ConfigurationProperties("lotto")
public record GameProperties(@NotEmpty Map<String, @NotNull @Valid Game> games) {

    public record Game(
            @NotBlank String country,
            @NotBlank String name,
            @NotNull ZoneId timezone,
            @NotEmpty List<@NotNull DayOfWeek> drawDays,
            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime drawTime,
            @NotEmpty List<@NotNull @Valid Rule> rules,
            List<@NotNull @Valid BuyLink> buyLinks) {

        @AssertTrue(message = "{config.games.rule-dates}")
        public boolean isRuleOrderValid() {
            if (rules == null) {
                return true;
            }
            LocalDate previous = null;
            for (final Rule rule : rules) {
                if (rule == null || rule.validFrom() == null) {
                    continue;
                }
                if (previous != null && !rule.validFrom().isAfter(previous)) {
                    return false;
                }
                previous = rule.validFrom();
            }
            return true;
        }

        @AssertTrue(message = "{config.games.current-divisions}")
        public boolean isCurrentDivisionsPresent() {
            if (rules == null || rules.isEmpty() || rules.get(rules.size() - 1) == null) {
                return true;
            }
            final List<List<Integer>> divisions = rules.get(rules.size() - 1).divisions();
            return divisions != null && !divisions.isEmpty();
        }
    }

    public record Rule(
            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate validFrom,
            @NotNull @Valid NumberRange main,
            @NotNull @Valid ExtraRange extra,
            List<List<Integer>> divisions) {

        @AssertTrue(message = "{config.games.same-pool}")
        public boolean isSamePoolValid() {
            return main == null || extra == null || extra.pool() != Pool.SAME
                    || (main.min() == extra.min() && main.max() == extra.max()
                    && (long) main.count() + extra.count() <= (long) main.max() - main.min() + 1);
        }

        @AssertTrue(message = "{config.games.divisions}")
        public boolean isDivisionsValid() {
            if (main == null || extra == null || divisions == null) {
                return true;
            }
            for (final List<Integer> division : divisions) {
                if (division == null || division.size() != 2
                        || division.get(0) == null || division.get(1) == null) {
                    return false;
                }
                final int matchedMain = division.get(0);
                final int matchedExtra = division.get(1);
                if (matchedMain < 0 || matchedMain > main.count()
                        || matchedExtra < 0 || matchedExtra > extra.count()
                        || (extra.pool() == Pool.SAME && matchedExtra > main.count() - matchedMain)) {
                    return false;
                }
            }
            return true;
        }
    }

    public record NumberRange(@Positive int min, @Positive int max, @Positive int count) {

        @AssertTrue(message = "{config.games.range}")
        public boolean isRangeValid() {
            return min <= max && count <= (long) max - min + 1;
        }
    }

    public record ExtraRange(@Positive int min, @Positive int max, @Positive int count, @NotNull Pool pool) {

        @AssertTrue(message = "{config.games.range}")
        public boolean isRangeValid() {
            return min <= max && count <= (long) max - min + 1;
        }
    }

    public enum Pool {
        SAME, SEPARATE
    }

    public record BuyLink(@NotBlank String label, @NotNull URI url) {
    }
}

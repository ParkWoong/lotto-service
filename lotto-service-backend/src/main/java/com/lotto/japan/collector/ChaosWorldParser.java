package com.lotto.japan.collector;

import com.lotto.common.collector.DrawInput;
import com.lotto.common.properties.CollectorProperties.JapanGame;
import com.lotto.common.properties.GameProperties.Rule;
import com.lotto.common.service.GameRuleService;
import com.lotto.common.service.NumberValidation;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ChaosWorldParser {

    private static final Pattern ARRAY = Pattern.compile("\\w+\\s*=\\s*new\\s+Array\\s*\\(([^()]*)\\)\\s*;?");
    private static final Pattern DATE = Pattern.compile("\"([0-9]{4}/[0-9]{1,2}/[0-9]{1,2})\"");
    private static final Pattern PRIZE = Pattern.compile("[0-9]+");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("uuuu/M/d")
            .withResolverStyle(ResolverStyle.STRICT);

    private final GameRuleService rules;

    public List<DrawInput> parse(
            final String game, final JapanGame settings, final String numbersFile, final String datesFile) {
        final String[] numbers = cells(numbersFile);
        final String[] dates = cells(datesFile);
        final int dateWidth = 1 + settings.prizeColumns();
        if (dates.length == 0 || !"\"dummy\"".equals(dates[0]) || (dates.length - 1) % dateWidth != 0) {
            throw new IllegalArgumentException();
        }

        final List<DrawInput> draws = new ArrayList<>();
        int index = 0;
        for (int start = 1; start < dates.length; start += dateWidth) {
            final LocalDate date = date(dates[start]);
            for (int prize = start + 1; prize < start + dateWidth; prize++) {
                if (!PRIZE.matcher(dates[prize]).matches()) {
                    throw new IllegalArgumentException();
                }
            }

            final Rule rule = rules.ruleAt(game, date);
            final int drawNo = draws.size() + 1;
            final int mainStart = index + 1;
            final int extraStart = mainStart + rule.main().count();
            final int end = extraStart + rule.extra().count();
            if (end > numbers.length || Integer.parseInt(numbers[index]) != drawNo) {
                throw new IllegalArgumentException();
            }

            final List<Integer> main = numbers(numbers, mainStart, extraStart);
            final List<Integer> extra = numbers(numbers, extraStart, end);
            NumberValidation.winningNumbers(rule, main, extra);
            draws.add(new DrawInput(game, date, drawNo, main, extra));
            index = end;
        }
        if (index != numbers.length) {
            throw new IllegalArgumentException();
        }
        return draws;
    }

    private String[] cells(final String script) {
        final String data = script.lines()
                .filter(line -> !line.stripLeading().startsWith("//"))
                .collect(Collectors.joining("\n"))
                .strip();
        final Matcher array = ARRAY.matcher(data);
        if (!array.matches()) {
            throw new IllegalArgumentException();
        }
        final String payload = array.group(1).strip();
        if (payload.isEmpty()) {
            return new String[0];
        }
        return Arrays.stream(payload.split(",", -1))
                .map(String::strip)
                .toArray(String[]::new);
    }

    private LocalDate date(final String cell) {
        final Matcher date = DATE.matcher(cell);
        if (!date.matches()) {
            throw new IllegalArgumentException();
        }
        try {
            return LocalDate.parse(date.group(1), DATE_FORMAT);
        } catch (final DateTimeException failure) {
            throw new IllegalArgumentException();
        }
    }

    private List<Integer> numbers(final String[] cells, final int from, final int to) {
        return Arrays.stream(cells, from, to)
                .map(Integer::valueOf)
                .toList();
    }
}

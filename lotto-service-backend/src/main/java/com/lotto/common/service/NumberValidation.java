package com.lotto.common.service;

import com.lotto.common.properties.GameProperties.Pool;
import com.lotto.common.properties.GameProperties.Rule;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class NumberValidation {

    private NumberValidation() {
    }

    public static WinningNumbers winningNumbers(final Rule rule, final List<Integer> main, final List<Integer> extra) {
        final Set<Integer> drawMain = validate(main, rule.main().min(), rule.main().max(), rule.main().count());
        final Set<Integer> drawExtra = validate(extra, rule.extra().min(), rule.extra().max(), rule.extra().count());
        if (rule.extra().pool() == Pool.SAME && !Collections.disjoint(drawMain, drawExtra)) {
            throw new IllegalArgumentException();
        }

        return new WinningNumbers(drawMain, drawExtra);
    }

    static Set<Integer> validate(final List<Integer> numbers, final int min, final int max, final int count) {
        if (numbers == null || numbers.size() != count) {
            throw new IllegalArgumentException();
        }
        final Set<Integer> distinct = new HashSet<>(numbers);
        if (distinct.size() != count
                || numbers.stream().anyMatch(number -> number == null || number < min || number > max)) {
            throw new IllegalArgumentException();
        }
        return distinct;
    }

    public record WinningNumbers(Set<Integer> main, Set<Integer> extra) {
    }
}

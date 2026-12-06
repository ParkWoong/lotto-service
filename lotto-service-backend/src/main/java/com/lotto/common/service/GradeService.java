package com.lotto.common.service;

import com.lotto.common.properties.GameProperties.Pool;
import com.lotto.common.properties.GameProperties.Rule;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

@Service
public class GradeService {

    public Grade grade(final Rule rule, final Numbers pick, final Numbers draw) {
        final List<List<Integer>> divisions = rule.divisions();
        if (divisions == null || divisions.isEmpty()) {
            throw new IllegalArgumentException();
        }

        final boolean samePool = rule.extra().pool() == Pool.SAME;
        final Set<Integer> pickMain = validate(pick.main(), rule.main().min(), rule.main().max(), rule.main().count());
        final Set<Integer> pickExtra = validate(pick.extra(), rule.extra().min(), rule.extra().max(),
                samePool ? 0 : rule.extra().count());
        final Set<Integer> drawMain = validate(draw.main(), rule.main().min(), rule.main().max(), rule.main().count());
        final Set<Integer> drawExtra = validate(draw.extra(), rule.extra().min(), rule.extra().max(), rule.extra().count());
        if (samePool && countMatches(drawMain, drawExtra) > 0) {
            throw new IllegalArgumentException();
        }

        final int matchedMain = countMatches(pickMain, drawMain);
        final int matchedExtra = countMatches(samePool ? pickMain : pickExtra, drawExtra);
        for (int i = 0; i < divisions.size(); i++) {
            final List<Integer> division = divisions.get(i);
            if (matchedMain == division.get(0) && matchedExtra >= division.get(1)) {
                return new Grade(i + 1, matchedMain, matchedExtra);
            }
        }
        return new Grade(0, matchedMain, matchedExtra);
    }

    private Set<Integer> validate(final List<Integer> numbers, final int min, final int max, final int count) {
        final Set<Integer> distinct = new HashSet<>(numbers);
        if (numbers.size() != count || distinct.size() != count
                || numbers.stream().anyMatch(number -> number < min || number > max)) {
            throw new IllegalArgumentException();
        }
        return distinct;
    }

    private int countMatches(final Set<Integer> selected, final Set<Integer> winning) {
        return (int) selected.stream()
                .filter(winning::contains)
                .count();
    }

    public record Grade(int prizeRank, int matchedMain, int matchedExtra) {
    }
}

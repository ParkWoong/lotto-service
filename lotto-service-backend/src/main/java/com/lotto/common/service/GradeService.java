package com.lotto.common.service;

import com.lotto.common.properties.GameProperties.Pool;
import com.lotto.common.properties.GameProperties.Rule;
import com.lotto.common.service.NumberValidation.WinningNumbers;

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
        final Set<Integer> pickMain = NumberValidation.validate(
                pick.main(), rule.main().min(), rule.main().max(), rule.main().count());
        final Set<Integer> pickExtra = NumberValidation.validate(pick.extra(), rule.extra().min(), rule.extra().max(),
                samePool ? 0 : rule.extra().count());
        final WinningNumbers winning = NumberValidation.winningNumbers(rule, draw.main(), draw.extra());

        final int matchedMain = countMatches(pickMain, winning.main());
        final int matchedExtra = countMatches(samePool ? pickMain : pickExtra, winning.extra());
        for (int i = 0; i < divisions.size(); i++) {
            final List<Integer> division = divisions.get(i);
            if (matchedMain == division.get(0) && matchedExtra >= division.get(1)) {
                return new Grade(i + 1, matchedMain, matchedExtra);
            }
        }
        return new Grade(0, matchedMain, matchedExtra);
    }

    private int countMatches(final Set<Integer> selected, final Set<Integer> winning) {
        return (int) selected.stream()
                .filter(winning::contains)
                .count();
    }

    public record Grade(int prizeRank, int matchedMain, int matchedExtra) {
    }
}

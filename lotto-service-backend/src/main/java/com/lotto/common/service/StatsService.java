package com.lotto.common.service;

import com.lotto.common.entity.Draw;
import com.lotto.common.entity.DrawPickStats;
import com.lotto.common.entity.Pick;
import com.lotto.common.properties.RetentionProperties;
import com.lotto.common.repository.DrawPickStatsRepository;
import com.lotto.common.repository.DrawRepository;
import com.lotto.common.repository.PickRepository;
import com.lotto.common.repository.StrategyRepository;
import com.lotto.common.service.GradeService.Grade;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class StatsService {

    static final String WEIGHTED_AI = "WEIGHTED_AI";
    static final String RANDOM = "RANDOM";

    private final DrawRepository draws;
    private final PickRepository picks;
    private final DrawPickStatsRepository stats;
    private final StrategyRepository strategies;
    private final GradeService grades;
    private final GameRuleService rules;
    private final RetentionProperties retention;
    private final TransactionTemplate transaction;
    private final Clock clock;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void gradePending() {
        final long started = System.nanoTime();
        final List<Draw> pending = draws.findByGradedAtIsNullOrderByIdAsc();
        for (final Draw draw : pending) {
            transaction.executeWithoutResult(status ->
                    draws.findDrawByIdAndGradedAtIsNull(draw.getId()).ifPresent(this::gradeDraw));
        }
        log.info("""

                [GRADE] 판정 · 집계 완료
                  draws   : {}
                  elapsed : {}ms""", pending.size(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
    }

    @Transactional
    public int cleanup() {
        final long started = System.nanoTime();
        final LocalDateTime cutoff = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
                .minusDays(retention.pickDays());
        final int deleted = picks.deleteExpiredGraded(WEIGHTED_AI, cutoff);
        log.info("""

                [CLEANUP] 보관 정리 완료
                  cutoff  : {}
                  deleted : {}
                  elapsed : {}ms""", cutoff, deleted, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        return deleted;
    }

    private void gradeDraw(final Draw draw) {
        final long started = System.nanoTime();
        final String game = draw.getGame();
        final List<Pick> targets = picks.findByGameAndDrawDate(game, draw.getDrawDate());
        final LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        final Map<Bucket, DrawPickStats> rows = new HashMap<>();
        if (!targets.isEmpty()) {
            final var rule = rules.ruleAt(game, draw.getDrawDate());
            final Numbers winning = new Numbers(draw.getMainNumbers(), draw.getExtraNumbers());
            for (final Pick pick : targets) {
                final Grade grade = grades.grade(rule, new Numbers(pick.getMainNumbers(), pick.getExtraNumbers()),
                        winning);
                final byte rank = (byte) grade.prizeRank();
                pick.recordGrade(rank, (byte) grade.matchedMain(), (byte) grade.matchedExtra());
                rows.computeIfAbsent(new Bucket(pick.getAlgorithm(), rank), key -> DrawPickStats.builder()
                                .game(game)
                                .drawDate(draw.getDrawDate())
                                .algorithm(key.algorithm())
                                .prizeRank(key.rank())
                                .createdAt(now)
                                .build())
                        .recordMatch(grade.matchedMain(), grade.matchedExtra());
            }
        }
        if (targets.isEmpty()) {
            // 번호가 없는 회차(백필 등)는 graded_at만 찍는다. 수천 건이라 요약 로그 하나로 충분하다.
            draw.markGraded(now);
            log.debug("[GRADE] game: {}, draw: {}, picks: 0", game, draw.getDrawDate());
            return;
        }
        log.info("""

                [GRADE] 회차 판정 완료
                  game    : {}
                  draw    : {}
                  picks   : {}
                  elapsed : {}ms""", game, draw.getDrawDate(), targets.size(),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));

        final long statsStarted = System.nanoTime();
        stats.deleteForDraw(game, draw.getDrawDate());
        stats.saveAll(rows.values());
        strategies.findByGameAndDrawDate(game, draw.getDrawDate()).ifPresent(strategy -> {
            final List<Pick> ai = targets.stream()
                    .filter(pick -> WEIGHTED_AI.equals(pick.getAlgorithm())
                            && strategy.getId().equals(pick.getStrategyId()))
                    .toList();
            if (!ai.isEmpty()) {
                final int main = ai.stream().mapToInt(Pick::getMatchedMain).sum();
                final int extra = ai.stream().mapToInt(Pick::getMatchedExtra).sum();
                final int best = ai.stream().mapToInt(Pick::getPrizeRank).filter(rank -> rank > 0).min().orElse(0);
                strategy.recordScore(average(main, ai.size()), average(extra, ai.size()), (byte) best, now);
            }
        });
        draw.markGraded(now);
        log.info("""

                [STATS] 회차 집계 완료
                  game    : {}
                  draw    : {}
                  rows    : {}
                  elapsed : {}ms""", game, draw.getDrawDate(), rows.size(),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - statsStarted));
    }

    static BigDecimal average(final long sum, final long count) {
        return BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(count), 3, RoundingMode.HALF_UP);
    }

    private record Bucket(String algorithm, byte rank) {
    }
}

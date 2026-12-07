package com.lotto.common.service;

import com.lotto.common.properties.GameProperties;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class LottoBatchService {

    private final CollectService collector;
    private final StatsService stats;
    private final StrategyService strategies;
    private final BanditService bandit;
    private final GameProperties games;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public synchronized void runOnce() {
        final long started = System.nanoTime();
        log.info("""

                [SCHEDULER] 배치 시작
                  games : {}""", games.games().size());
        boolean completed = false;
        try {
            collector.collect(null);
            collector.checkDelays();
            stats.gradePending();
            final List<String> gameKeys = games.games().keySet().stream()
                    .sorted()
                    .toList();
            gameKeys.forEach(this::replay);
            gameKeys.forEach(this::prepareNext);
            completed = true;
        } finally {
            log.info("""

                    [SCHEDULER] 배치 종료
                      completed : {}
                      elapsed   : {}ms""", completed, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        }
    }

    private void replay(final String game) {
        try {
            bandit.replay(game);
        } catch (final RuntimeException failure) {
            log.error("[AI] game: {}, replay failed", game, failure);
        }
    }

    private void prepareNext(final String game) {
        try {
            strategies.prepareNext(game);
        } catch (final RuntimeException failure) {
            // 한 게임이 실패해도 나머지 게임 추천은 계속 만든다.
            log.error("[SCHEDULER] game: {}, prepareNext failed", game, failure);
        }
    }
}

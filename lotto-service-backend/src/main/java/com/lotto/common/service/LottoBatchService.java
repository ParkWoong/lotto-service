package com.lotto.common.service;

import com.lotto.common.properties.GameProperties;

import static org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration.APPLICATION_TASK_EXECUTOR_BEAN_NAME;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class LottoBatchService {

    private final CollectService collector;
    private final StatsService stats;
    private final StrategyService strategies;
    private final BanditService bandit;
    private final GameProperties games;
    private final TaskExecutor executor;
    private final AtomicBoolean running = new AtomicBoolean();

    public LottoBatchService(final CollectService collector, final StatsService stats, final StrategyService strategies,
                             final BanditService bandit, final GameProperties games,
                             @Qualifier(APPLICATION_TASK_EXECUTOR_BEAN_NAME) final TaskExecutor executor) {
        this.collector = collector;
        this.stats = stats;
        this.strategies = strategies;
        this.bandit = bandit;
        this.games = games;
        this.executor = executor;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void runOnce() {
        if (!running.compareAndSet(false, true)) {
            log.info("[SCHEDULER] 실행 중인 배치가 있어 정기 배치를 건너뜁니다.");
            return;
        }
        run(false);
    }

    public boolean startManual() {
        if (!running.compareAndSet(false, true)) {
            return false;
        }
        try {
            executor.execute(() -> {
                try {
                    run(true);
                } catch (final RuntimeException failure) {
                    log.error("[SCHEDULER] 수동 배치 실패", failure);
                }
            });
            return true;
        } catch (final RuntimeException failure) {
            running.set(false);
            throw failure;
        }
    }

    private void run(final boolean manual) {
        final long started = System.nanoTime();
        boolean completed = false;
        try {
            log.info("""

                    [SCHEDULER] 배치 시작
                      manual : {}
                      games  : {}""", manual, games.games().size());
            collector.collect(null);
            collector.checkDelays();
            stats.gradePending();
            final List<String> gameKeys = games.games().keySet().stream()
                    .sorted()
                    .toList();
            gameKeys.forEach(this::replay);
            gameKeys.forEach(game -> prepareNext(game, manual));
            completed = true;
        } finally {
            running.set(false);
            log.info("""

                    [SCHEDULER] 배치 종료
                      manual    : {}
                      completed : {}
                      elapsed   : {}ms""", manual, completed, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        }
    }

    private void replay(final String game) {
        try {
            bandit.replay(game);
        } catch (final RuntimeException failure) {
            log.error("[AI] game: {}, replay failed", game, failure);
        }
    }

    private void prepareNext(final String game, final boolean manual) {
        try {
            strategies.prepareNext(game, manual);
        } catch (final RuntimeException failure) {
            // 한 게임이 실패해도 나머지 게임 추천은 계속 만든다.
            log.error("[SCHEDULER] game: {}, prepareNext failed", game, failure);
        }
    }
}

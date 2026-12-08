package com.lotto.common.service;

import com.lotto.common.entity.Strategy;
import com.lotto.common.notify.BatchAlertService;
import com.lotto.common.notify.BatchAlertService.Failure;
import com.lotto.common.notify.BatchAlertService.Stage;
import com.lotto.common.properties.GameProperties;
import com.lotto.common.service.CollectService.CollectResult;

import static org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration.APPLICATION_TASK_EXECUTOR_BEAN_NAME;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    private final BatchAlertService alerts;
    private final AtomicBoolean running = new AtomicBoolean();

    public LottoBatchService(final CollectService collector, final StatsService stats, final StrategyService strategies,
                             final BanditService bandit, final GameProperties games, final BatchAlertService alerts,
                             @Qualifier(APPLICATION_TASK_EXECUTOR_BEAN_NAME) final TaskExecutor executor) {
        this.collector = collector;
        this.stats = stats;
        this.strategies = strategies;
        this.bandit = bandit;
        this.games = games;
        this.executor = executor;
        this.alerts = alerts;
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
        List<CollectResult> collected = List.of();
        final Map<String, Strategy> prepared = new LinkedHashMap<>();
        final List<Failure> failures = new ArrayList<>();
        boolean completed = false;
        try {
            log.info("""

                    [SCHEDULER] 배치 시작
                      manual : {}
                      games  : {}""", manual, games.games().size());
            collected = collector.collect(null);
            collector.checkDelays();
            stats.gradePending();
            final List<String> gameKeys = games.games().keySet().stream()
                    .sorted()
                    .toList();
            gameKeys.forEach(game -> replay(game, failures));
            gameKeys.forEach(game -> prepareNext(game, manual, prepared, failures));
            completed = true;
        } catch (final RuntimeException | Error failure) {
            failures.add(new Failure(null, Stage.BATCH, failure));
            throw failure;
        } finally {
            running.set(false);
            final long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            log.info("""

                    [SCHEDULER] 배치 종료
                      manual    : {}
                      completed : {}
                      elapsed   : {}ms""", manual, completed, elapsed);
            alerts.send(manual, completed, elapsed, collected, prepared, failures);
        }
    }

    private void replay(final String game, final List<Failure> failures) {
        try {
            bandit.replay(game);
        } catch (final RuntimeException failure) {
            failures.add(new Failure(game, Stage.REPLAY, failure));
            log.error("[AI] game: {}, replay failed", game, failure);
        }
    }

    private void prepareNext(final String game, final boolean manual, final Map<String, Strategy> prepared,
                             final List<Failure> failures) {
        try {
            prepared.put(game, strategies.prepareNext(game, manual));
        } catch (final RuntimeException failure) {
            failures.add(new Failure(game, Stage.STRATEGY, failure));
            // 한 게임이 실패해도 나머지 게임 추천은 계속 만든다.
            log.error("[SCHEDULER] game: {}, prepareNext failed", game, failure);
        }
    }
}

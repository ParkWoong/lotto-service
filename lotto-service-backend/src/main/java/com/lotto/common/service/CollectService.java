package com.lotto.common.service;

import com.lotto.common.collector.DrawCollector;
import com.lotto.common.collector.DrawCollector.Source;
import com.lotto.common.collector.DrawInput;
import com.lotto.common.entity.CollectStatus;
import com.lotto.common.entity.Draw;
import com.lotto.common.exception.ErrorCode;
import com.lotto.common.exception.LottoException;
import com.lotto.common.notify.CollectAlertService;
import com.lotto.common.notify.CollectAlertService.Notice;
import com.lotto.common.properties.CollectorProperties;
import com.lotto.common.properties.GameProperties;
import com.lotto.common.properties.NotifyProperties;
import com.lotto.common.repository.CollectStatusRepository;
import com.lotto.common.repository.DrawRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class CollectService {

    private final List<DrawCollector> collectors;
    private final GameProperties games;
    private final CollectorProperties properties;
    private final GameRuleService rules;
    private final DrawRepository draws;
    private final CollectStatusRepository statuses;
    private final TransactionTemplate transaction;
    private final MessageSource messages;
    private final Clock clock;
    private final DrawScheduleService schedule;
    private final NotifyProperties notifications;
    private final CollectAlertService alerts;
    private final Map<String, Object> gameLocks = new ConcurrentHashMap<>();

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<CollectResult> collect(final String game) {
        if (game != null) {
            requireGame(game);
            final DrawCollector source = collector(game).orElseThrow(() -> new LottoException(ErrorCode.NOT_FOUND));
            return List.of(collect(game, source, source::fetch));
        }
        final Map<DrawCollector, Function<String, Optional<List<DrawInput>>>> runs = new HashMap<>();
        return games.games().keySet().stream()
                .sorted()
                .flatMap(key -> collector(key).stream()
                        .map(source -> collect(key, source, runs.computeIfAbsent(source, DrawCollector::startRun))))
                .toList();
    }

    public ManualResult enter(final DrawInput input) {
        final String game = input.game();
        requireGame(game);
        validate(input);
        if (input.drawNo() != null && collector(game).map(DrawCollector::source).orElse(null) == Source.NY_OPEN_DATA) {
            throw new IllegalArgumentException();
        }

        synchronized (lock(game)) {
            return transaction.execute(status -> {
                final Draw incoming = toDraw(input, Source.ADMIN);
                final Draw byDate = draws.findByGameAndDrawDate(game, input.drawDate()).orElse(null);
                final Draw byNumber = input.drawNo() == null ? null
                        : draws.findByGameAndDrawNo(game, input.drawNo()).orElse(null);
                final Draw existing = matchingDraw(incoming, byDate, byNumber);
                return existing != null ? new ManualResult(existing, false)
                        : new ManualResult(draws.save(incoming), true);
            });
        }
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void checkDelays() {
        for (final String game : games.games().keySet()) {
            synchronized (lock(game)) {
                final Notice notice = transaction.execute(tx -> {
                    final LocalDateTime now = now();
                    final LocalDate due = dueDate(game, now);
                    final CollectStatus status = statuses.findById(game).orElseGet(() -> new CollectStatus(game));
                    final boolean arrived = draws.existsByGameAndDrawDate(game, due);
                    final Notice change;
                    if (!arrived) {
                        change = alerts.delay(status, due, now);
                    } else {
                        change = CollectStatus.DELAY.equals(status.getAlertState())
                                ? alerts.recovery(status, now) : null;
                    }
                    if (change != null) {
                        statuses.save(status);
                    }
                    return change;
                });
                alerts.send(notice);
            }
        }
    }

    private LocalDate dueDate(final String game, final LocalDateTime now) {
        return schedule.latestDueDrawAt(game, now.toInstant(ZoneOffset.UTC).minus(notifications.delayGrace()))
                .toLocalDate();
    }

    public LocalDate latestDrawDate(final String game) {
        return draws.findFirstByGameOrderByDrawDateDesc(game)
                .map(Draw::getDrawDate)
                .orElse(null);
    }

    private CollectResult collect(final String game, final DrawCollector collector,
                                  final Function<String, Optional<List<DrawInput>>> fetch) {
        synchronized (lock(game)) {
            final long started = System.nanoTime();
            log.info("""

                    [COLLECT] 수집 시작
                      game   : {}
                      source : {}""", game, collector.source());
            if (collector.source() == Source.CHAOS_WORLD && recentJapanAttempt(game)) {
                log.info("""

                        [COLLECT] 요청 간격 미달로 건너뜀
                          game     : {}
                          interval : {}""", game, properties.japan().minimumRequestInterval());
                return complete(game, 0, 0, latestDrawDate(game), started);
            }
            final Optional<List<DrawInput>> batch;
            try {
                batch = fetch.apply(game);
                batch.ifPresent(rows -> validateBatch(game, collector.source(), collector.drawNoStep(game), rows));
            } catch (final LottoException failure) {
                return failure(game, failure.getMessageKey(), started, failure.getMessageArguments());
            } catch (final IllegalArgumentException failure) {
                return failure(game, "collect.error.invalid-data", started);
            }
            final List<DrawInput> rows = batch.orElseGet(List::of);
            final StoreResult stored;
            try {
                stored = transaction.execute(status -> store(game, collector.source(), rows));
            } catch (final LottoException failure) {
                return failure(game, "collect.error.conflict", started);
            } catch (final RuntimeException failure) {
                return failure(game, "collect.error.storage", started);
            }
            alerts.send(stored.notice());
            return complete(game, stored.inserted(), rows.size() - stored.inserted(), latestDrawDate(game), started);
        }
    }

    private boolean recentJapanAttempt(final String game) {
        final LocalDateTime cutoff = now().minus(properties.japan().minimumRequestInterval());
        return statuses.findById(game)
                .map(status -> newerThan(status.getLastSuccessAt(), cutoff) || newerThan(status.getLastFailureAt(), cutoff))
                .orElse(false);
    }

    private boolean newerThan(final LocalDateTime time, final LocalDateTime cutoff) {
        return time != null && time.isAfter(cutoff);
    }

    private void validateBatch(final String game, final Source source, final int step, final List<DrawInput> rows) {
        final Set<LocalDate> dates = new HashSet<>();
        final boolean numbered = source.hasDrawNumbers();
        final int storedMax = (source == Source.DH_LOTTERY || (source == Source.LOTTERYWEST && !rows.isEmpty()))
                ? draws.findFirstByGameAndDrawNoIsNotNullOrderByDrawNoDesc(game).map(Draw::getDrawNo).orElse(0)
                : 0;
        final long nextStoredDrawNo = storedMax + (long) step;
        long expectedDrawNo = nextStoredDrawNo;
        if (source == Source.LOTTERYWEST && !rows.isEmpty()) {
            final Integer firstDrawNo = rows.get(0).drawNo();
            if (firstDrawNo == null || firstDrawNo < nextStoredDrawNo) {
                throw new IllegalArgumentException();
            }
            expectedDrawNo = firstDrawNo;
        }
        final long firstExpectedDrawNo = expectedDrawNo;
        for (final DrawInput row : rows) {
            if (!game.equals(row.game()) || !dates.add(row.drawDate())
                    || (numbered && (row.drawNo() == null || row.drawNo() != expectedDrawNo))
                    || (source == Source.NY_OPEN_DATA && row.drawNo() != null)) {
                throw new IllegalArgumentException();
            }
            validate(row);
            expectedDrawNo += step;
        }
        if (storedMax > 0 && firstExpectedDrawNo > nextStoredDrawNo) {
            log.warn("""

                    [COLLECT] 수집 원본 범위 밖 누락 회차
                      game    : {}
                      missing : {}~{}""", game, nextStoredDrawNo, firstExpectedDrawNo - step);
        }
    }

    private void validate(final DrawInput input) {
        if (input.drawDate() == null || (input.drawNo() != null && input.drawNo() < 1)) {
            throw new IllegalArgumentException();
        }
        NumberValidation.winningNumbers(rules.ruleAt(input.game(), input.drawDate()), input.main(), input.extra());
    }

    private StoreResult store(final String game, final Source source, final List<DrawInput> rows) {
        final List<Draw> pending = new ArrayList<>();
        if (!rows.isEmpty()) {
            final Map<LocalDate, Draw> byDate = new HashMap<>();
            final Map<Integer, Draw> byNumber = new HashMap<>();
            for (final Draw existing : draws.findByGame(game)) {
                byDate.put(existing.getDrawDate(), existing);
                if (existing.getDrawNo() != null) {
                    byNumber.put(existing.getDrawNo(), existing);
                }
            }
            for (final DrawInput row : rows) {
                final Draw incoming = toDraw(row, source);
                final boolean isNew = matchingDraw(incoming, byDate.get(row.drawDate()), byNumber.get(row.drawNo())) == null;
                if (isNew) {
                    pending.add(incoming);
                }
                log.debug("[COLLECT] game: {}, drawDate: {}, drawNo: {}, new: {}",
                        game, row.drawDate(), row.drawNo(), isNew);
            }
            draws.saveAll(pending);
        }

        final CollectStatus status = statuses.findById(game).orElseGet(() -> new CollectStatus(game));
        final LocalDateTime now = now();
        status.recordSuccess(now);
        final boolean stillDelayed = CollectStatus.DELAY.equals(status.getAlertState())
                && !draws.existsByGameAndDrawDate(game, dueDate(game, now));
        final Notice notice = stillDelayed ? null : alerts.recovery(status, now);
        statuses.save(status);
        return new StoreResult(pending.size(), notice);
    }

    private Draw matchingDraw(final Draw incoming, final Draw byDate, final Draw byNumber) {
        if ((byNumber != null && !byNumber.getDrawDate().equals(incoming.getDrawDate()))
                || (byDate != null && (!byDate.getMainNumbers().equals(incoming.getMainNumbers())
                || !byDate.getExtraNumbers().equals(incoming.getExtraNumbers())
                || (byDate.getDrawNo() != null && incoming.getDrawNo() != null
                && !byDate.getDrawNo().equals(incoming.getDrawNo()))))) {
            throw new LottoException(ErrorCode.CONFLICT);
        }
        return byDate;
    }

    private CollectResult failure(final String game, final String messageKey, final long started, final Object... args) {
        final String error = messages.getMessage(messageKey, args, Locale.KOREAN);
        log.warn("""

                [COLLECT] 수집 실패
                  game    : {}
                  reason  : {}
                  elapsed : {}ms""", game, error, elapsed(started));
        final Notice notice = transaction.execute(tx -> {
            final CollectStatus status = statuses.findById(game).orElseGet(() -> new CollectStatus(game));
            final LocalDateTime now = now();
            status.recordFailure(now, error);
            final Notice change = alerts.failure(status, now);
            statuses.save(status);
            return change;
        });
        alerts.send(notice);
        return new CollectResult(game, Result.FAILED, 0, latestDrawDate(game), error);
    }

    private CollectResult complete(
            final String game, final int inserted, final int skipped, final LocalDate latest, final long started) {
        log.info("""

                [COLLECT] 저장 결과
                  game     : {}
                  inserted : {}
                  skipped  : {}
                  latest   : {}
                  elapsed  : {}ms""", game, inserted, skipped, latest, elapsed(started));
        return new CollectResult(game, inserted == 0 ? Result.NO_NEW : Result.SUCCESS, inserted, latest, null);
    }

    private Draw toDraw(final DrawInput input, final Source source) {
        return Draw.builder()
                .game(input.game())
                .drawDate(input.drawDate())
                .drawNo(input.drawNo())
                .mainNumbers(input.main().stream().sorted().toList())
                .extraNumbers(input.extra().stream().sorted().toList())
                .source(source.name())
                .createdAt(now())
                .build();
    }

    private void requireGame(final String game) {
        if (game == null || !games.games().containsKey(game)) {
            throw new LottoException(ErrorCode.NOT_FOUND);
        }
    }

    private Optional<DrawCollector> collector(final String game) {
        return collectors.stream().filter(candidate -> candidate.games().contains(game)).findFirst();
    }

    private Object lock(final String game) {
        return gameLocks.computeIfAbsent(game, key -> new Object());
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    private long elapsed(final long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    private record StoreResult(int inserted, Notice notice) {
    }

    public record CollectResult(String game, Result result, int inserted, LocalDate latestDrawDate, String error) {
    }

    public enum Result {
        SUCCESS, NO_NEW, FAILED
    }

    public record ManualResult(Draw draw, boolean inserted) {
    }
}

package com.lotto.common.service;

import com.lotto.common.collector.DrawCollector;
import com.lotto.common.collector.DrawCollector.Source;
import com.lotto.common.collector.DrawInput;
import com.lotto.common.entity.CollectStatus;
import com.lotto.common.entity.Draw;
import com.lotto.common.exception.ErrorCode;
import com.lotto.common.exception.LottoException;
import com.lotto.common.properties.CollectorProperties;
import com.lotto.common.properties.GameProperties;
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
    private final Map<String, Object> gameLocks = new ConcurrentHashMap<>();

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<CollectResult> collect(final String game) {
        if (game != null) {
            requireGame(game);
            return List.of(collect(game, collector(game).orElseThrow(() -> new LottoException(ErrorCode.NOT_FOUND))));
        }
        return games.games().keySet().stream()
                .sorted()
                .flatMap(key -> collector(key).stream().map(source -> collect(key, source)))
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

    public LocalDate latestDrawDate(final String game) {
        return draws.findFirstByGameOrderByDrawDateDesc(game)
                .map(Draw::getDrawDate)
                .orElse(null);
    }

    private CollectResult collect(final String game, final DrawCollector collector) {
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
                batch = collector.fetch(game);
                batch.ifPresent(rows -> validateBatch(game, collector.source(), rows));
            } catch (final LottoException failure) {
                return failure(game, failure.getMessageKey(), started, failure.getMessageArguments());
            } catch (final IllegalArgumentException failure) {
                return failure(game, "collect.error.invalid-data", started);
            }
            if (batch.isEmpty()) {
                return complete(game, 0, 0, latestDrawDate(game), started);
            }

            final List<DrawInput> rows = batch.orElseThrow();
            final int inserted;
            try {
                inserted = transaction.execute(status -> store(game, collector.source(), rows));
            } catch (final LottoException failure) {
                return failure(game, "collect.error.conflict", started);
            } catch (final RuntimeException failure) {
                return failure(game, "collect.error.storage", started);
            }
            return complete(game, inserted, rows.size() - inserted, latestDrawDate(game), started);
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

    private void validateBatch(final String game, final Source source, final List<DrawInput> rows) {
        final Set<LocalDate> dates = new HashSet<>();
        int expectedDrawNo = 1;
        for (final DrawInput row : rows) {
            if (!game.equals(row.game()) || !dates.add(row.drawDate())
                    || (source == Source.CHAOS_WORLD && !Integer.valueOf(expectedDrawNo).equals(row.drawNo()))
                    || (source == Source.NY_OPEN_DATA && row.drawNo() != null)) {
                throw new IllegalArgumentException();
            }
            validate(row);
            expectedDrawNo++;
        }
    }

    private void validate(final DrawInput input) {
        if (input.drawDate() == null || (input.drawNo() != null && input.drawNo() < 1)) {
            throw new IllegalArgumentException();
        }
        NumberValidation.winningNumbers(rules.ruleAt(input.game(), input.drawDate()), input.main(), input.extra());
    }

    private int store(final String game, final Source source, final List<DrawInput> rows) {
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
        status.recordSuccess(now());
        statuses.save(status);
        return pending.size();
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
        transaction.executeWithoutResult(transactionStatus -> {
            final CollectStatus status = statuses.findById(game).orElseGet(() -> new CollectStatus(game));
            status.recordFailure(now(), error);
            statuses.save(status);
        });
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

    public record CollectResult(String game, Result result, int inserted, LocalDate latestDrawDate, String error) {
    }

    public enum Result {
        SUCCESS, NO_NEW, FAILED
    }

    public record ManualResult(Draw draw, boolean inserted) {
    }
}

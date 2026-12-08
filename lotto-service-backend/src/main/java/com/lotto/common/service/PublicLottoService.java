package com.lotto.common.service;

import com.lotto.common.controller.AdminController.DrawResponse;
import com.lotto.common.entity.CollectStatus;
import com.lotto.common.entity.Draw;
import com.lotto.common.entity.DrawPickStats;
import com.lotto.common.entity.Pick;
import com.lotto.common.entity.Strategy;
import com.lotto.common.exception.ErrorCode;
import com.lotto.common.exception.LottoException;
import com.lotto.common.properties.ApiProperties;
import com.lotto.common.properties.GameProperties;
import com.lotto.common.properties.GameProperties.BuyLink;
import com.lotto.common.properties.GameProperties.Game;
import com.lotto.common.properties.GameProperties.Pool;
import com.lotto.common.properties.GameProperties.Rule;
import com.lotto.common.repository.CollectStatusRepository;
import com.lotto.common.repository.DrawPickStatsRepository;
import com.lotto.common.repository.DrawRepository;
import com.lotto.common.repository.DrawRepository.DrawDate;
import com.lotto.common.repository.PickRepository;
import com.lotto.common.repository.StrategyRepository;

import static com.lotto.common.service.StatsService.RANDOM;
import static com.lotto.common.service.StatsService.WEIGHTED_AI;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicLottoService {

    private static final DateTimeFormatter DATE_FORMAT = new DateTimeFormatterBuilder()
            .appendValue(ChronoField.YEAR_OF_ERA, 4)
            .appendLiteral('-')
            .appendValue(ChronoField.MONTH_OF_YEAR, 2)
            .appendLiteral('-')
            .appendValue(ChronoField.DAY_OF_MONTH, 2)
            .parseDefaulting(ChronoField.ERA, 1)
            .toFormatter(Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);

    private final GameProperties games;
    private final GameRuleService rules;
    private final DrawScheduleService schedule;
    private final ApiProperties api;
    private final CollectStatusRepository statuses;
    private final DrawRepository draws;
    private final DrawPickStatsRepository stats;
    private final StrategyRepository strategies;
    private final PickRepository picks;
    private final PickEngine engine;
    private final Clock clock;

    public List<GameSummary> games() {
        return games.games().keySet().stream()
                .sorted()
                .map(this::gameSummary)
                .toList();
    }

    private GameSummary gameSummary(final String key) {
        final Game game = rules.game(key);
        final Rule rule = rules.currentRule(key);
        final ZonedDateTime next = schedule.nextDrawAt(key);
        final boolean ready = draws.existsByGame(key)
                && statuses.findById(key).map(CollectStatus::getAlertState)
                        .filter(CollectStatus.NONE::equals).isPresent();
        return new GameSummary(key, game.country(), game.name(), game.timezone().getId(), next.toLocalDate(),
                next.toOffsetDateTime(), new RuleSummary(
                        new MainSummary(rule.main().min(), rule.main().max(), rule.main().count()),
                        new ExtraSummary(rule.extra().min(), rule.extra().max(), rule.extra().count(), rule.extra().pool()),
                        rule.divisions().size()),
                game.buyLinks(), ready);
    }

    public DrawStats drawStats(final String game, final int limit) {
        requireGame(game);
        if (limit < 1) {
            throw new IllegalArgumentException();
        }

        final List<Draw> recent = draws.findByGameAndGradedAtIsNotNullOrderByDrawDateDesc(
                game, Limit.of(Math.min(limit, api.drawStatsMaxLimit())));
        if (recent.isEmpty()) {
            return new DrawStats(game, List.of());
        }
        final List<LocalDate> dates = recent.stream().map(Draw::getDrawDate).toList();
        final Map<LocalDate, List<DrawPickStats>> byDate = stats.findByGameAndDrawDateIn(game, dates).stream()
                .collect(Collectors.groupingBy(DrawPickStats::getDrawDate));
        final boolean showRank6Plus = rules.currentRule(game).divisions().size() > 5;
        return new DrawStats(game, recent.stream().map(draw -> {
            final List<DrawPickStats> rows = byDate.getOrDefault(draw.getDrawDate(), List.of());
            return new DrawRow(draw.getDrawDate(), draw.getDrawNo(), pickCount(rows), ranks(rows, 5),
                    showRank6Plus ? rows.stream().filter(row -> row.getPrizeRank() >= 6)
                            .mapToLong(DrawPickStats::getPickCount).sum() : null);
        }).toList());
    }

    public AiStats aiStats(final String game) {
        requireGame(game);
        final List<LocalDate> dates = strategies.findGradedDrawDates(game);
        final int divisions = rules.currentRule(game).divisions().size();
        return new AiStats(game, dates.size(), List.of(
                algorithmStats(game, dates, WEIGHTED_AI, divisions),
                algorithmStats(game, dates, RANDOM, divisions)));
    }

    private AlgorithmStats algorithmStats(
            final String game, final List<LocalDate> dates, final String algorithm, final int divisions) {
        final List<DrawPickStats> rows = dates.isEmpty() ? List.of()
                : stats.findByGameAndDrawDateInAndAlgorithm(game, dates, algorithm);
        final long count = pickCount(rows);
        return new AlgorithmStats(algorithm, count,
                count == 0 ? BigDecimal.ZERO : StatsService.average(
                        rows.stream().mapToLong(DrawPickStats::getMatchedMainSum).sum(), count),
                count == 0 ? BigDecimal.ZERO : StatsService.average(
                        rows.stream().mapToLong(DrawPickStats::getMatchedExtraSum).sum(), count),
                ranks(rows, divisions));
    }

    public DrawResponse latest(final String expected, final String country, final String game) {
        requireCountry(expected, country, game);
        return draws.findFirstByGameOrderByDrawDateDesc(game)
                .map(DrawResponse::from)
                .orElseThrow(() -> new LottoException(ErrorCode.NOT_FOUND));
    }

    public DatedDrawResponse drawByDate(
            final String expected, final String country, final String game, final String drawDate) {
        requireCountry(expected, country, game);
        final LocalDate date = parseDate(drawDate);
        final DrawResponse draw = draws.findByGameAndDrawDate(game, date)
                .map(DrawResponse::from)
                .orElseThrow(() -> new LottoException(ErrorCode.NOT_FOUND));
        final LocalDate prevDrawDate = draws.findFirstByGameAndDrawDateLessThanOrderByDrawDateDesc(game, date)
                .map(DrawDate::getDrawDate)
                .orElse(null);
        final LocalDate nextDrawDate = draws.findFirstByGameAndDrawDateGreaterThanOrderByDrawDateAsc(game, date)
                .map(DrawDate::getDrawDate)
                .orElse(null);
        return new DatedDrawResponse(draw.game(), draw.drawDate(), draw.drawNo(), draw.main(), draw.extra(),
                draw.source(), prevDrawDate, nextDrawDate);
    }

    public DrawDates drawDates(final String expected, final String country, final String game) {
        requireCountry(expected, country, game);
        final List<LocalDate> dates = draws.findByGameOrderByDrawDateDesc(game)
                .stream()
                .map(DrawDate::getDrawDate)
                .toList();
        return new DrawDates(game, dates);
    }

    @Transactional
    public PickResponse picks(final String expected, final String country, final String game, final PickRequest request) {
        requireCountry(expected, country, game);
        if (request.algorithm() == null || request.count() == null
                || !request.count().isIntegralNumber() || !request.count().canConvertToInt()) {
            throw new IllegalArgumentException();
        }
        final int count = request.count().intValue();
        final LocalDate date = schedule.nextDrawDate(game);
        final List<Numbers> sets = switch (request.algorithm()) {
            case RANDOM -> engine.random(game, date, count);
            case "SEEDED" -> engine.seeded(game, date, parseDate(inputText(request.birthday())), count);
            case "NAME_SEEDED" -> engine.nameSeeded(game, date, inputText(request.name()), count);
            default -> throw new IllegalArgumentException();
        };

        final LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        picks.saveAll(sets.stream().map(numbers -> Pick.builder()
                .game(game)
                .drawDate(date)
                .algorithm(request.algorithm())
                .mainNumbers(numbers.main())
                .extraNumbers(numbers.extra())
                .createdAt(now)
                .build()).toList());
        return new PickResponse(game, date, request.algorithm(), sets);
    }

    public Recommendation recommendations(final String expected, final String country, final String game) {
        requireCountry(expected, country, game);
        final LocalDate date = schedule.nextDrawDate(game);
        final Strategy strategy = strategies.findByGameAndDrawDate(game, date)
                .orElseThrow(() -> new LottoException(ErrorCode.NOT_FOUND));
        final List<Numbers> sets = picks.findByStrategyIdAndAlgorithmOrderByIdAsc(strategy.getId(), WEIGHTED_AI)
                .stream()
                .map(pick -> new Numbers(pick.getMainNumbers(), pick.getExtraNumbers()))
                .toList();
        if (sets.isEmpty()) {
            throw new LottoException(ErrorCode.NOT_FOUND);
        }

        return new Recommendation(game, date, new StrategySummary(strategy.getColdWeight(), strategy.getHotWeight(),
                strategy.getRecentWindow(), strategy.getReason(), strategy.getReasonJa(), strategy.getReasonEn(),
                strategy.getModel(), strategy.isFallback(),
                strategy.getCreatedAt().toInstant(ZoneOffset.UTC), strategy.getReplayDraws(),
                strategy.getArmHitRate(), strategy.getRandomHitRate()), sets);
    }

    private void requireCountry(final String expected, final String country, final String game) {
        if (!expected.equals(country) || !requireGame(game).country().equals(country)) {
            throw new LottoException(ErrorCode.NOT_FOUND);
        }
    }

    private Game requireGame(final String game) {
        final Game configured = games.games().get(game);
        if (configured == null) {
            throw new LottoException(ErrorCode.NOT_FOUND);
        }
        return configured;
    }

    private LocalDate parseDate(final String text) {
        try {
            return LocalDate.parse(text, DATE_FORMAT);
        } catch (final DateTimeParseException failure) {
            throw new IllegalArgumentException();
        }
    }

    private String inputText(final JsonNode value) {
        if (value == null || !value.isString()) {
            throw new IllegalArgumentException();
        }
        return value.stringValue();
    }

    private long pickCount(final List<DrawPickStats> rows) {
        return rows.stream().mapToLong(DrawPickStats::getPickCount).sum();
    }

    private List<Long> ranks(final List<DrawPickStats> rows, final int divisions) {
        final long[] totals = new long[divisions + 1];
        for (final DrawPickStats row : rows) {
            final int rank = row.getPrizeRank();
            if (rank > 0 && rank <= divisions) {
                totals[rank] += row.getPickCount();
            }
        }
        return IntStream.rangeClosed(1, divisions).mapToObj(rank -> totals[rank]).toList();
    }

    public record GameSummary(String game, String country, String name, String timezone, LocalDate nextDrawDate,
                              OffsetDateTime nextDrawAt, RuleSummary rule, List<BuyLink> buyLinks, boolean ready) {
    }

    public record RuleSummary(MainSummary main, ExtraSummary extra, int divisionCount) {
    }

    public record MainSummary(int min, int max, int count) {
    }

    public record ExtraSummary(int min, int max, int count, Pool pool) {
    }

    public record DatedDrawResponse(String game, LocalDate drawDate, Integer drawNo, List<Integer> main,
                                    List<Integer> extra, String source, LocalDate prevDrawDate,
                                    LocalDate nextDrawDate) {
    }

    public record DrawDates(String game, List<LocalDate> dates) {
    }

    public record DrawStats(String game, List<DrawRow> rows) {
    }

    public record DrawRow(LocalDate drawDate, Integer drawNo, long totalPicks, List<Long> ranks, Long rank6Plus) {
    }

    public record AiStats(String game, int drawCount, List<AlgorithmStats> algorithms) {
    }

    public record AlgorithmStats(String algorithm, long picks, BigDecimal avgMatchedMain, BigDecimal avgMatchedExtra,
                                 List<Long> ranks) {
    }

    public record PickRequest(String algorithm, JsonNode count, JsonNode birthday, JsonNode name) {

        @Override
        public String toString() {
            return "PickRequest";
        }
    }

    public record PickResponse(String game, LocalDate drawDate, String algorithm, List<Numbers> sets) {
    }

    public record Recommendation(String game, LocalDate drawDate, StrategySummary strategy, List<Numbers> sets) {
    }

    public record StrategySummary(BigDecimal coldWeight, BigDecimal hotWeight, short recentWindow, String reason,
                                  String reasonJa, String reasonEn, String model, boolean fallback,
                                  Instant createdAt, Integer replayDraws,
                                  BigDecimal armHitRate, BigDecimal randomHitRate) {
    }
}

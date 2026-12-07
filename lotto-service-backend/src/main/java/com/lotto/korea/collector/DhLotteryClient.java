package com.lotto.korea.collector;

import com.lotto.common.collector.CollectorHttpClient;
import com.lotto.common.collector.DrawCollector;
import com.lotto.common.collector.DrawInput;
import com.lotto.common.entity.Draw;
import com.lotto.common.exception.ErrorCode;
import com.lotto.common.exception.LottoException;
import com.lotto.common.properties.CollectorProperties;
import com.lotto.common.properties.CollectorProperties.Korea;
import com.lotto.common.repository.DrawRepository;

import java.net.URI;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class DhLotteryClient implements DrawCollector {

    private static final int DRAW_DATE_LENGTH = 8;

    private final CollectorHttpClient http;
    private final CollectorProperties properties;
    private final DrawRepository draws;
    private final ObjectMapper mapper;

    @Override
    public Set<String> games() {
        return properties.korea().games();
    }

    @Override
    public Source source() {
        return Source.DH_LOTTERY;
    }

    @Override
    public Optional<List<DrawInput>> fetch(final String game) {
        final Korea korea = properties.korea();
        final int storedMax = draws.findFirstByGameAndDrawNoIsNotNullOrderByDrawNoDesc(game)
                .map(Draw::getDrawNo)
                .orElse(0);
        final List<DrawInput> batch = new ArrayList<>();
        final long started = System.nanoTime();
        int cursor = storedMax;
        int fetched = 0;
        long bytes = 0;
        try {
            for (int page = 0; page < korea.maxPages(); page++) {
                if (page > 0) {
                    TimeUnit.NANOSECONDS.sleep(korea.pageInterval().toNanos());
                }
                // 첫 회차 커서의 latest 요청은 실측에서 응답이 없었다.
                final boolean center = page == 0 && cursor <= korea.firstDrawNo();
                final int requestedDraw = center ? korea.firstDrawNo() : cursor;
                final byte[] body = http.get(pageUri(korea, center, requestedDraw))
                        .orElseThrow(() -> new LottoException(ErrorCode.INTERNAL_ERROR, "collect.error.response"));
                bytes += body.length;
                final JsonNode root = mapper.reader()
                        .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                        .readTree(body);
                final JsonNode rows = root == null ? null : root.path("data").path("list");
                if (rows == null || !rows.isArray()) {
                    throw new IllegalArgumentException();
                }
                fetched += rows.size();
                log.debug("[COLLECT] game: {}, cursor: {}, fetched: {}", game, requestedDraw, rows.size());
                for (final JsonNode row : rows) {
                    final DrawInput draw = draw(game, row);
                    if (draw.drawNo() > storedMax) {
                        batch.add(draw);
                    }
                    cursor = Math.max(cursor, draw.drawNo());
                }
                if (rows.size() == 0 || cursor <= korea.firstDrawNo()) {
                    break;
                }
            }
            batch.sort(Comparator.comparingInt(DrawInput::drawNo));
            return Optional.of(batch);
        } catch (final JacksonException | DateTimeException failure) {
            throw new IllegalArgumentException();
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new LottoException(ErrorCode.INTERNAL_ERROR, "collect.error.response");
        } finally {
            http.logReceived(game, fetched, bytes, started);
        }
    }

    private URI pageUri(final Korea korea, final boolean center, final int drawNo) {
        return UriComponentsBuilder.fromUri(korea.baseUrl())
                .path(korea.path())
                .queryParam(korea.directionParameter(), center ? korea.centerDirection() : korea.latestDirection())
                .queryParam(center ? korea.drawParameter() : korea.cursorParameter(), drawNo)
                .build()
                .encode()
                .toUri();
    }

    private DrawInput draw(final String game, final JsonNode row) {
        final int drawNo = number(row, "ltEpsd");
        final JsonNode date = row.path("ltRflYmd");
        if (drawNo < 1 || !date.isString() || date.stringValue().length() != DRAW_DATE_LENGTH) {
            throw new IllegalArgumentException();
        }
        return new DrawInput(game, LocalDate.parse(date.stringValue(), DateTimeFormatter.BASIC_ISO_DATE), drawNo,
                List.of(number(row, "tm1WnNo"), number(row, "tm2WnNo"), number(row, "tm3WnNo"),
                        number(row, "tm4WnNo"), number(row, "tm5WnNo"), number(row, "tm6WnNo")),
                List.of(number(row, "bnsWnNo")));
    }

    private int number(final JsonNode row, final String field) {
        final JsonNode value = row.path(field);
        if (!value.isIntegralNumber() || !value.canConvertToInt()) {
            throw new IllegalArgumentException();
        }
        return value.intValue();
    }
}

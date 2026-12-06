package com.lotto.usa.collector;

import com.lotto.common.collector.CollectorHttpClient;
import com.lotto.common.collector.DrawCollector;
import com.lotto.common.collector.DrawInput;
import com.lotto.common.properties.CollectorProperties;
import com.lotto.common.properties.CollectorProperties.ExtraNumber;
import com.lotto.common.properties.CollectorProperties.Usa;
import com.lotto.common.properties.CollectorProperties.UsaGame;

import java.net.URI;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class NyOpenDataClient implements DrawCollector {

    private final CollectorHttpClient http;
    private final CollectorProperties properties;
    private final ObjectMapper mapper;

    @Override
    public Set<String> games() {
        return properties.usa().games().keySet();
    }

    @Override
    public Source source() {
        return Source.NY_OPEN_DATA;
    }

    @Override
    public Optional<List<DrawInput>> fetch(final String game) {
        final Usa usa = properties.usa();
        final UsaGame settings = usa.games().get(game);
        final List<DrawInput> draws = new ArrayList<>();
        final Set<LocalDate> dates = new HashSet<>();
        final long started = System.nanoTime();
        long bytes = 0;
        try {
            int pageRows;
            do {
                final byte[] page = http.get(datasetUri(usa, settings, draws.size())).orElse(null);
                if (page == null) {
                    return Optional.of(List.of());
                }
                bytes += page.length;
                final JsonNode rows = mapper.reader()
                        .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                        .readTree(page);
                if (rows == null || !rows.isArray() || rows.size() > usa.pageSize()) {
                    throw new IllegalArgumentException();
                }
                pageRows = rows.size();
                for (final JsonNode row : rows) {
                    final DrawInput draw = draw(game, settings, row);
                    if (!dates.add(draw.drawDate())) {
                        throw new IllegalArgumentException();
                    }
                    draws.add(draw);
                }
            } while (pageRows == usa.pageSize());
            return Optional.of(draws);
        } catch (final JacksonException | DateTimeException failure) {
            throw new IllegalArgumentException();
        } finally {
            http.logReceived(game, draws.size(), bytes, started);
        }
    }

    private URI datasetUri(final Usa usa, final UsaGame settings, final int offset) {
        return UriComponentsBuilder.fromUri(usa.baseUrl())
                .path(usa.datasetPath())
                .queryParam(usa.limitParameter(), usa.pageSize())
                .queryParam(usa.orderParameter(), usa.order())
                .queryParam(usa.offsetParameter(), offset)
                .buildAndExpand(settings.datasetId())
                .encode()
                .toUri();
    }

    private DrawInput draw(final String game, final UsaGame settings, final JsonNode row) {
        final LocalDate date = LocalDateTime.parse(text(row, "draw_date")).toLocalDate();
        final List<Integer> main = new ArrayList<>(Arrays.stream(text(row, "winning_numbers").strip().split("\\s+"))
                .map(Integer::valueOf)
                .toList());
        final int extra = settings.extraNumber() == ExtraNumber.MEGA_BALL
                ? Integer.parseInt(text(row, "mega_ball")) : main.remove(main.size() - 1);
        return new DrawInput(game, date, null, main, List.of(extra));
    }

    private String text(final JsonNode row, final String name) {
        final JsonNode value = row.path(name);
        if (!value.isString()) {
            throw new IllegalArgumentException();
        }
        return value.stringValue();
    }
}

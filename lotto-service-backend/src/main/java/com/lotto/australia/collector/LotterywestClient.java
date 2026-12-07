package com.lotto.australia.collector;

import com.lotto.common.collector.CollectorHttpClient;
import com.lotto.common.collector.DrawCollector;
import com.lotto.common.collector.DrawInput;
import com.lotto.common.entity.Draw;
import com.lotto.common.exception.ErrorCode;
import com.lotto.common.exception.LottoException;
import com.lotto.common.properties.CollectorProperties;
import com.lotto.common.properties.CollectorProperties.Australia;
import com.lotto.common.repository.DrawRepository;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class LotterywestClient implements DrawCollector {

    private static final int DRAW_DATE_LENGTH = 10;

    private final CollectorHttpClient http;
    private final CollectorProperties properties;
    private final DrawRepository draws;
    private final ObjectMapper mapper;

    @Override
    public Set<String> games() {
        return properties.australia().games().keySet();
    }

    @Override
    public Source source() {
        return Source.LOTTERYWEST;
    }

    @Override
    public int drawNoStep(final String game) {
        return properties.australia().drawNoSteps().getOrDefault(game, 1);
    }

    @Override
    public Function<String, Optional<List<DrawInput>>> startRun() {
        final Mono<Response> response = Mono.fromSupplier(this::load).cache();
        return game -> fetch(game, response::block);
    }

    @Override
    public Optional<List<DrawInput>> fetch(final String game) {
        return fetch(game, this::load);
    }

    private Response load() {
        final Australia australia = properties.australia();
        final byte[] body = http.get(UriComponentsBuilder.fromUri(australia.baseUrl())
                        .path(australia.path())
                        .build()
                        .encode()
                        .toUri())
                .orElseThrow(() -> new LottoException(ErrorCode.INTERNAL_ERROR, "collect.error.response"));
        try {
            final JsonNode root = mapper.reader()
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
                            DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                    .readTree(body);
            if (root == null || !root.path("data").isObject()) {
                throw new IllegalArgumentException();
            }
            return new Response(root.path("data"), body.length);
        } catch (final JacksonException failure) {
            throw new IllegalArgumentException();
        }
    }

    private Optional<List<DrawInput>> fetch(final String game, final Supplier<Response> response) {
        final long started = System.nanoTime();
        final String id = properties.australia().games().get(game);
        if (id == null) {
            throw new IllegalArgumentException();
        }
        final int storedMax = draws.findFirstByGameAndDrawNoIsNotNullOrderByDrawNoDesc(game)
                .map(Draw::getDrawNo)
                .orElse(0);
        final Response snapshot = response.get();
        final JsonNode rows = snapshot.data().path(id).path("results");
        http.logReceived(game, rows.isArray() ? rows.size() : 0, snapshot.bytes(), started);
        if (!rows.isArray()) {
            throw new IllegalArgumentException();
        }
        final List<DrawInput> batch = new ArrayList<>();
        for (final JsonNode row : rows) {
            final DrawInput draw = draw(game, row);
            if (draw.drawNo() > storedMax) {
                batch.add(draw);
            }
        }
        batch.sort(Comparator.comparingInt(DrawInput::drawNo));
        return Optional.of(batch);
    }

    private DrawInput draw(final String game, final JsonNode row) {
        final JsonNode drawNo = row.path("draw_num");
        final JsonNode date = row.path("draw_date");
        if (!drawNo.isIntegralNumber() || !drawNo.canConvertToInt() || drawNo.intValue() < 1
                || !date.isString() || date.stringValue().length() != DRAW_DATE_LENGTH) {
            throw new IllegalArgumentException();
        }
        try {
            return new DrawInput(game, LocalDate.parse(date.stringValue()), drawNo.intValue(),
                    numbers(row.path("winning_numbers")), numbers(row.path("supplementary_numbers")));
        } catch (final DateTimeException failure) {
            throw new IllegalArgumentException();
        }
    }

    private List<Integer> numbers(final JsonNode values) {
        if (!values.isObject()) {
            throw new IllegalArgumentException();
        }
        final List<Integer> numbers = new ArrayList<>(values.size());
        for (int i = 1; i <= values.size(); i++) {
            final JsonNode number = values.path(Integer.toString(i));
            if (!number.isString()) {
                throw new IllegalArgumentException();
            }
            numbers.add(Integer.parseInt(number.stringValue()));
        }
        return numbers;
    }

    private record Response(JsonNode data, int bytes) {
    }
}

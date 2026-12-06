package com.lotto.japan.collector;

import com.lotto.common.collector.CollectorHttpClient;
import com.lotto.common.collector.DrawCollector;
import com.lotto.common.collector.DrawInput;
import com.lotto.common.properties.CollectorProperties;
import com.lotto.common.properties.CollectorProperties.Japan;
import com.lotto.common.properties.CollectorProperties.JapanGame;

import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ChaosWorldClient implements DrawCollector {

    private final CollectorHttpClient http;
    private final ChaosWorldParser parser;
    private final CollectorProperties properties;

    @Override
    public Set<String> games() {
        return properties.japan().games().keySet();
    }

    @Override
    public Source source() {
        return Source.CHAOS_WORLD;
    }

    @Override
    public Optional<List<DrawInput>> fetch(final String game) {
        final Japan japan = properties.japan();
        final JapanGame settings = japan.games().get(game);
        final long started = System.nanoTime();
        long bytes = 0;
        int fetched = 0;
        try {
            final byte[] numbers = http.get(fileUri(japan, settings.numbersFile())).orElse(null);
            if (numbers == null) {
                return Optional.of(List.of());
            }
            bytes = numbers.length;
            final byte[] dates = http.get(fileUri(japan, settings.datesFile())).orElse(null);
            if (dates == null) {
                return Optional.of(List.of());
            }
            bytes += dates.length;

            final List<DrawInput> draws = parser.parse(game, settings, decode(japan, numbers), decode(japan, dates));
            fetched = draws.size();
            return Optional.of(draws);
        } finally {
            http.logReceived(game, fetched, bytes, started);
        }
    }

    private URI fileUri(final Japan japan, final String name) {
        return UriComponentsBuilder.fromUri(japan.baseUrl())
                .path(japan.filePath())
                .buildAndExpand(name)
                .toUri();
    }

    private String decode(final Japan japan, final byte[] bytes) {
        try {
            return japan.encoding().newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (final CharacterCodingException failure) {
            throw new IllegalArgumentException();
        }
    }
}

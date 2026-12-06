package com.lotto.common.collector;

import com.lotto.common.exception.ErrorCode;
import com.lotto.common.exception.LottoException;
import com.lotto.common.properties.CollectorProperties;

import java.net.URI;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

@Slf4j
@Component
public class CollectorHttpClient {

    private final WebClient client;
    private final CollectorProperties properties;

    public CollectorHttpClient(final WebClient.Builder builder, final CollectorProperties properties) {
        this.properties = properties;
        this.client = builder.clone()
                .codecs(codecs -> codecs.defaultCodecs()
                        .maxInMemorySize(Math.toIntExact(properties.maxResponseSize().toBytes())))
                .build();
    }

    public Optional<byte[]> get(final URI uri) {
        return client.get()
                .uri(uri)
                .exchangeToMono(response -> {
                    if (response.statusCode().value() == 404) {
                        return response.releaseBody().then(Mono.<byte[]>empty());
                    }
                    if (!response.statusCode().is2xxSuccessful()) {
                        return response.releaseBody().then(Mono.<byte[]>error(
                                new LottoException(ErrorCode.INTERNAL_ERROR, "collect.error.http",
                                        response.statusCode().value())));
                    }
                    return response.bodyToMono(byte[].class);
                })
                .timeout(properties.timeout())
                .onErrorMap(TimeoutException.class,
                        failure -> new LottoException(ErrorCode.INTERNAL_ERROR, "collect.error.timeout"))
                .onErrorMap(failure -> !(failure instanceof LottoException),
                        failure -> new LottoException(ErrorCode.INTERNAL_ERROR, "collect.error.response"))
                .blockOptional()
                .filter(bytes -> bytes.length > 0);
    }

    public void logReceived(final String game, final int fetched, final long bytes, final long started) {
        log.info("""

                [COLLECT] 원본 받음
                  game    : {}
                  fetched : {}
                  bytes   : {}
                  elapsed : {}ms""", game, fetched, bytes, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
    }
}

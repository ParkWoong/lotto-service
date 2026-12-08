package com.lotto.common.ai;

import com.lotto.common.entity.Strategy;
import com.lotto.common.properties.AiProperties;
import com.lotto.common.properties.AiProperties.Bounds;
import com.lotto.common.properties.GameProperties.Rule;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.netty.channel.ChannelOption;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;
import reactor.netty.http.client.PrematureCloseException;
import reactor.util.retry.Retry;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
public class OllamaClient {

    private final WebClient client;
    private final ObjectMapper mapper;
    private final AiProperties properties;

    public OllamaClient(final WebClient.Builder builder, final ObjectMapper mapper, final AiProperties properties) {
        this.mapper = mapper;
        this.properties = properties;
        final HttpClient http = HttpClient.create()
                .disableRetry(true)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, Math.toIntExact(properties.connectTimeout().toMillis()));
        this.client = builder.clone()
                .clientConnector(new ReactorClientHttpConnector(http))
                .build();
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public synchronized Result recommend(final String game, final LocalDate drawDate, final String prompt) {
        if (!properties.enabled()) {
            return Result.fallback(Failure.DISABLED);
        }

        final long started = System.nanoTime();
        final Failure healthFailure = checkHealth();
        log.info("""

                [AI] 모델 확인
                  model   : {}
                  healthy : {}
                  reason  : {}
                  elapsed : {}ms""", properties.model(), healthFailure == null, healthFailure,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        if (healthFailure != null) {
            return Result.fallback(healthFailure);
        }

        log.info("""

                [AI] 전략 요청
                  game        : {}
                  draw        : {}
                  model       : {}
                  promptChars : {}""", game, drawDate, properties.model(), prompt.length());
        final Response response;
        try {
            response = chat(strategyRequest(prompt), "chat");
        } catch (final RuntimeException error) {
            return Result.fallback(failure(error));
        }

        if (response == null || !response.done() || response.message() == null
                || response.message().content() == null) {
            return Result.fallback(Failure.INVALID_RESPONSE);
        }
        final String content = response.message().content();
        debugContent(content);

        final Integer totalMs = milliseconds(response.totalDuration());
        final Integer loadMs = milliseconds(response.loadDuration());
        final Integer tokens = response.evalCount();
        try {
            return new Result(validate(content), null, totalMs, loadMs, tokens);
        } catch (final JacksonException | IllegalArgumentException error) {
            return new Result(null, Failure.INVALID_RESPONSE, totalMs, loadMs, tokens);
        }
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public synchronized Optional<String> translate(
            final String game, final LocalDate date, final Locale language, final String reason) {
        final int limit = properties.bounds().maxTranslationChars();
        return requestText(game, date, language.toLanguageTag(), "text", limit, properties.translatePrompt(),
                language.getDisplayLanguage(Locale.ENGLISH), limit, reason);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public synchronized Optional<String> explain(final Strategy strategy, final String gameName, final Rule rule) {
        final int limit = properties.bounds().maxExplanationChars();
        return requestText(strategy.getGame(), strategy.getDrawDate(), Locale.KOREAN.toLanguageTag(),
                "reason", limit, properties.explainPrompt(),
                gameName, rule.main().count(), rule.main().min(), rule.main().max(),
                rule.extra().count(), rule.extra().min(), rule.extra().max(), rule.extra().pool(),
                strategy.getColdWeight(), strategy.getHotWeight(), strategy.getRecentWindow(),
                strategy.getReplayDraws(), strategy.getArmHitRate(), strategy.getRandomHitRate(), limit);
    }

    private Optional<String> requestText(
            final String game, final LocalDate date, final String language, final String field,
            final int limit, final Resource template, final Object... arguments) {
        if (!properties.enabled()) {
            return Optional.empty();
        }
        final long started = System.nanoTime();
        String text = null;
        Failure reason = null;
        Response response = null;
        try {
            final String prompt = String.format(Locale.ROOT, template.getContentAsString(StandardCharsets.UTF_8),
                    arguments);
            log.info("""

                    [AI] 설명문 요청
                      game        : {}
                      draw        : {}
                      language    : {}
                      model       : {}
                      promptChars : {}""", game, date, language, properties.model(), prompt.length());
            response = chat(request(prompt, false,
                    Map.of(field, Map.of("type", "string", "maxLength", limit)), List.of(field)), field);
            if (response == null || !response.done() || response.message() == null
                    || response.message().content() == null) {
                throw new IllegalArgumentException();
            }
            final String content = response.message().content();
            debugContent(content);
            final JsonNode root = decode(content, JsonNode.class);
            final JsonNode value = root.path(field);
            if (!root.isObject() || !value.isString()) {
                throw new IllegalArgumentException();
            }
            final String trimmed = value.stringValue().strip();
            if (trimmed.isBlank() || trimmed.codePointCount(0, trimmed.length()) > limit) {
                throw new IllegalArgumentException();
            }
            text = trimmed;
        } catch (final IOException | RuntimeException error) {
            reason = failure(error);
        }

        log.info("""

                [AI] 설명문 결과
                  game     : {}
                  draw     : {}
                  language : {}
                  elapsed  : {}ms
                  tokens   : {}
                  fallback : {}
                  reason   : {}""", game, date, language, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
                response == null ? null : response.evalCount(), reason != null, reason);
        return Optional.ofNullable(text);
    }

    private Response chat(final Map<String, Object> request, final String operation) {
        return decode(exchange(client.post()
                .uri(properties.url().resolve(properties.path()))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request), operation), Response.class);
    }

    private void debugContent(final String content) {
        if (log.isDebugEnabled()) {
            log.debug("[AI] 응답 원문: {}", content.substring(0,
                    Math.min(content.length(), properties.debugResponseChars())));
        }
    }

    private Failure checkHealth() {
        try {
            final Tags tags = decode(exchange(client.get().uri(properties.url().resolve(properties.healthPath())),
                    "health"), Tags.class);
            return tags != null && tags.models() != null && tags.models().stream()
                    .anyMatch(model -> model != null && properties.model().equals(model.name()))
                    ? null : Failure.UNAVAILABLE;
        } catch (final WebClientResponseException error) {
            return Failure.UNAVAILABLE;
        } catch (final RuntimeException error) {
            return failure(error);
        }
    }

    private String exchange(final WebClient.RequestHeadersSpec<?> request, final String operation) {
        Mono<String> response = request.retrieve().bodyToMono(String.class).timeout(properties.readTimeout());
        if (properties.retry().maxAttempts() > 1) {
            response = response.retryWhen(Retry.fixedDelay(properties.retry().maxAttempts() - 1L,
                            properties.retry().backoff())
                    .filter(error -> failure(error) != Failure.INVALID_RESPONSE)
                    .doBeforeRetry(signal -> log.info("""

                            [AI] 연결 또는 타임아웃 재시도
                              operation : {}
                              retry     : {}
                              reason    : {}""", operation, signal.totalRetries() + 1, failure(signal.failure())))
                    .onRetryExhaustedThrow((policy, signal) -> signal.failure()));
        }
        return response.block();
    }

    private Map<String, Object> strategyRequest(final String prompt) {
        final Bounds bounds = properties.bounds();
        final Map<String, Object> weight = Map.of("type", "number", "minimum", bounds.minWeight(),
                "maximum", bounds.maxWeight());
        final Map<String, Object> fields = Map.of(
                "cold_weight", weight,
                "hot_weight", weight,
                "recent_window", Map.of("type", "integer", "minimum", bounds.minWindow(), "maximum", bounds.maxWindow()),
                "reason", Map.of("type", "string", "maxLength", bounds.maxReasonChars()));
        return request(prompt, properties.think(), fields, List.of("cold_weight", "hot_weight", "recent_window", "reason"));
    }

    private Map<String, Object> request(final String prompt, final boolean think,
                                        final Map<String, Object> fields, final List<String> required) {
        final Duration keepAlive = properties.keepAlive();
        final String keepAliveValue = keepAlive.equals(Duration.ofMinutes(keepAlive.toMinutes()))
                ? keepAlive.toMinutes() + "m" : keepAlive.toMillis() + "ms";
        return Map.of("model", properties.model(), "stream", false, "think", think,
                "keep_alive", keepAliveValue, "options", Map.of("temperature", properties.temperature()),
                "format", Map.of("type", "object", "properties", fields, "required", required),
                "messages", List.of(Map.of("role", "user", "content", prompt)));
    }

    private <T> T decode(final String body, final Class<T> type) {
        return body == null ? null : mapper.readerFor(type)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .readValue(body);
    }

    private Decision validate(final String content) {
        final JsonNode root = decode(content, JsonNode.class);
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException();
        }
        final Bounds bounds = properties.bounds();
        final BigDecimal cold = weight(root.path("cold_weight"), bounds);
        final BigDecimal hot = weight(root.path("hot_weight"), bounds);
        final JsonNode window = root.path("recent_window");
        final JsonNode reason = root.path("reason");
        if (!window.isIntegralNumber() || !window.canConvertToInt()
                || window.intValue() < bounds.minWindow() || window.intValue() > bounds.maxWindow()
                || !reason.isString() || reason.stringValue().codePointCount(0, reason.stringValue().length())
                        > bounds.maxReasonChars()) {
            throw new IllegalArgumentException();
        }
        return new Decision(cold, hot, window.intValue(), reason.stringValue());
    }

    private BigDecimal weight(final JsonNode node, final Bounds bounds) {
        if (!node.isNumber()) {
            throw new IllegalArgumentException();
        }
        final BigDecimal value = node.decimalValue();
        if (value.compareTo(bounds.minWeight()) < 0 || value.compareTo(bounds.maxWeight()) > 0) {
            throw new IllegalArgumentException();
        }
        return value;
    }

    private Integer milliseconds(final Long nanos) {
        if (nanos == null || nanos < 0) {
            return null;
        }
        final long millis = TimeUnit.NANOSECONDS.toMillis(nanos);
        return millis <= Integer.MAX_VALUE ? (int) millis : null;
    }

    private Failure failure(final Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof TimeoutException || cause instanceof SocketTimeoutException) {
                return Failure.TIMEOUT;
            }
            if (cause instanceof SocketException || cause instanceof UnknownHostException
                    || cause instanceof PrematureCloseException) {
                return Failure.CONNECTION;
            }
        }
        return Failure.INVALID_RESPONSE;
    }

    public enum Failure {
        DISABLED, UNAVAILABLE, TIMEOUT, CONNECTION, INVALID_RESPONSE
    }

    public record Decision(BigDecimal cold, BigDecimal hot, int window, String reason) {
    }

    public record Result(Decision decision, Failure failure, Integer totalMs, Integer loadMs, Integer evalCount) {

        public static Result fallback(final Failure failure) {
            return new Result(null, failure, null, null, null);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Tags(List<Model> models) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Model(String name) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Response(
            Message message, boolean done,
            @JsonProperty("total_duration") Long totalDuration,
            @JsonProperty("load_duration") Long loadDuration,
            @JsonProperty("eval_count") Integer evalCount) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Message(String content) {
    }
}

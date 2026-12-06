package com.lotto.common.notify;

import com.lotto.common.properties.NotifyProperties;

import java.net.URI;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Component
public class SlackWebhookClient {

    private final WebClient client;
    private final NotifyProperties.Slack properties;

    public SlackWebhookClient(final WebClient.Builder builder, final NotifyProperties properties) {
        this.client = builder.build();
        this.properties = properties.slack();
    }

    public Result send(final String text) {
        final String configured = properties.webhookUrl();
        if (configured == null || configured.isBlank()) {
            return Result.SKIPPED;
        }
        try {
            final URI uri = URI.create(configured.strip());
            if (!allowed(uri)) {
                return Result.REJECTED;
            }
            return client.post()
                    .uri(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of("text", text))
                    .exchangeToMono(response -> response.bodyToMono(String.class)
                            .map(body -> response.statusCode().is2xxSuccessful() && "ok".equals(body))
                            .defaultIfEmpty(false))
                    .blockOptional(properties.timeout()).orElse(false) ? Result.SENT : Result.FAILED;
        } catch (final IllegalArgumentException invalid) {
            return Result.REJECTED;
        } catch (final RuntimeException failure) {
            return Result.FAILED;
        }
    }

    private boolean allowed(final URI uri) {
        final String host = uri.getHost();
        final boolean slack = "https".equalsIgnoreCase(uri.getScheme())
                && ("hooks.slack.com".equalsIgnoreCase(host) || "hooks.slack-gov.com".equalsIgnoreCase(host));
        final boolean local = "http".equalsIgnoreCase(uri.getScheme())
                && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host));
        return (slack || local) && uri.getUserInfo() == null && uri.getFragment() == null;
    }

    public enum Result {
        SKIPPED, REJECTED, SENT, FAILED
    }
}

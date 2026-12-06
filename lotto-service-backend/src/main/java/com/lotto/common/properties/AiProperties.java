package com.lotto.common.properties;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

@ConfigurationProperties("lotto.ai")
public record AiProperties(
        boolean enabled,
        URI url,
        String model,
        String path,
        String healthPath,
        double temperature,
        boolean think,
        Duration connectTimeout,
        Duration readTimeout,
        Duration keepAlive,
        int concurrency,
        Retry retry,
        Resource prompt) {

    public record Retry(int maxAttempts, Duration backoff) {
    }
}

package com.lotto.common.properties;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.util.List;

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
        Resource prompt,
        Resource translatePrompt,
        Resource explainPrompt,
        int summaryTopNumbers,
        int feedbackDraws,
        int debugResponseChars,
        Bounds bounds,
        Defaults defaults,
        Bandit bandit) {

    public record Bandit(
            boolean enabled, List<BigDecimal> coldWeights, List<BigDecimal> hotWeights, List<Integer> windows,
            int setsPerDraw, long seed, BigDecimal refineWeightDelta, int refineWindowDelta, int summaryArms) {
    }

    public record Bounds(BigDecimal minWeight, BigDecimal maxWeight, int minWindow, int maxWindow,
                         int maxReasonChars, int maxTranslationChars, int maxExplanationChars) {
    }

    public record Defaults(BigDecimal coldWeight, BigDecimal hotWeight, int recentWindow, String model) {
    }

    public record Retry(int maxAttempts, Duration backoff) {
    }
}

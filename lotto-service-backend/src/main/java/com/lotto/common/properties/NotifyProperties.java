package com.lotto.common.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Validated
@ConfigurationProperties("lotto.notify")
public record NotifyProperties(@Positive int failureThreshold, @NotNull Duration delayGrace, @Valid Slack slack) {

    public record Slack(String webhookUrl, @NotNull Duration timeout) {

        @Override
        public String toString() {
            return "Slack[timeout=" + timeout + "]";
        }
    }
}

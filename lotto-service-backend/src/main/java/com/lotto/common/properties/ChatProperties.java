package com.lotto.common.properties;

import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Validated
@ConfigurationProperties("lotto.chat")
public record ChatProperties(
        @NotBlank String path, @NotNull Duration messageInterval, @Positive int maxMessageLength,
        @Positive int maxNicknameLength, @NotNull Duration retention, @Positive int historyLimit,
        @NotNull Duration banDuration, @NotNull Pattern linkPattern, List<String> blockedWords,
        List<String> allowedOrigins, @NotBlank String clientIpHeader, @NotNull List<String> trustedProxies) {
}

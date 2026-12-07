package com.lotto.common.properties;

import java.net.URI;
import java.nio.charset.Charset;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.hibernate.validator.constraints.time.DurationMin;

@Validated
@ConfigurationProperties("lotto.collector")
public record CollectorProperties(
        @NotNull Duration timeout,
        @NotNull DataSize maxResponseSize,
        @NotNull @Valid Japan japan,
        @NotNull @Valid Usa usa,
        @NotNull @Valid Korea korea,
        @NotNull @Valid Australia australia) {

    public record Japan(
            @NotNull URI baseUrl,
            @NotBlank String filePath,
            @NotNull Charset encoding,
            @NotNull Duration minimumRequestInterval,
            @NotEmpty Map<String, @Valid JapanGame> games) {
    }

    public record JapanGame(@NotBlank String numbersFile, @NotBlank String datesFile, @Positive int prizeColumns) {
    }

    public record Usa(
            @NotNull URI baseUrl,
            @NotBlank String datasetPath,
            @NotBlank String limitParameter,
            @NotBlank String orderParameter,
            @NotBlank String offsetParameter,
            @NotBlank String order,
            @Positive int pageSize,
            @NotEmpty Map<String, @Valid UsaGame> games) {
    }

    public record UsaGame(@NotBlank String datasetId, @NotNull ExtraNumber extraNumber) {
    }

    public record Korea(
            @NotNull URI baseUrl,
            @NotBlank String path,
            @NotBlank String directionParameter,
            @NotBlank String drawParameter,
            @NotBlank String cursorParameter,
            @NotBlank String centerDirection,
            @NotBlank String latestDirection,
            @Positive int firstDrawNo,
            @NotNull @DurationMin(millis = 1) Duration pageInterval,
            @Positive int maxPages,
            @NotEmpty Set<@NotBlank String> games) {
    }

    public enum ExtraNumber {
        LAST_IN_WINNING_NUMBERS, MEGA_BALL
    }

    public record Australia(
            @NotNull URI baseUrl,
            @NotBlank String path,
            @NotEmpty Map<@NotBlank String, @NotBlank String> games,
            @NotNull Map<@NotBlank String, @Positive Integer> drawNoSteps) {
    }
}

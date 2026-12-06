package com.lotto.common.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Positive;

@Validated
@ConfigurationProperties("lotto.retention")
public record RetentionProperties(@Positive int pickDays) {
}

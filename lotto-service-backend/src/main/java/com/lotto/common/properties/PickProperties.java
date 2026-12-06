package com.lotto.common.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Positive;

@Validated
@ConfigurationProperties("lotto.pick")
public record PickProperties(@Positive int maxCount, @Positive int nameMaxLength) {
}

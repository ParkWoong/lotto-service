package com.lotto.common.collector;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DrawInput(
        @NotBlank String game,
        @NotNull LocalDate drawDate,
        @Positive Integer drawNo,
        @NotNull List<@NotNull Integer> main,
        @NotNull List<@NotNull Integer> extra) {
}

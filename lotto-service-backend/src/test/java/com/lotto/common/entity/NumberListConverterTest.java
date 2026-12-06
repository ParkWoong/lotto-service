package com.lotto.common.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class NumberListConverterTest {

    @Test
    void convertsSortedNumbersAndOptionalExtras() {
        final NumberListConverter converter = new NumberListConverter();
        assertThat(converter.convertToDatabaseColumn(List.of(11, 3, 19))).isEqualTo("3,11,19");
        assertThat(converter.convertToEntityAttribute("3,11,19")).containsExactly(3, 11, 19);
        assertThat(converter.convertToDatabaseColumn(List.of())).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isEmpty();
    }
}

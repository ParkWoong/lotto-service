package com.lotto.common.entity;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class NumberListConverter implements AttributeConverter<List<Integer>, String> {

    private static final String DELIMITER = ",";

    @Override
    public String convertToDatabaseColumn(final List<Integer> numbers) {
        if (numbers == null || numbers.isEmpty()) {
            return null;
        }
        return numbers.stream()
                .sorted()
                .map(String::valueOf)
                .collect(Collectors.joining(DELIMITER));
    }

    @Override
    public List<Integer> convertToEntityAttribute(final String stored) {
        if (stored == null) {
            return List.of();
        }
        return Arrays.stream(stored.split(DELIMITER))
                .map(Integer::valueOf)
                .sorted()
                .toList();
    }
}

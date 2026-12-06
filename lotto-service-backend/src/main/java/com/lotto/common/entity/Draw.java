package com.lotto.common.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@Entity
@Table(name = "draw")
public class Draw {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "game", length = 20, nullable = false)
    private String game;

    @Column(name = "draw_date", nullable = false)
    private LocalDate drawDate;

    @Column(name = "draw_no")
    private Integer drawNo;

    @Convert(converter = NumberListConverter.class)
    @Column(name = "main_numbers", length = 40, nullable = false)
    private List<Integer> mainNumbers;

    @Convert(converter = NumberListConverter.class)
    @Column(name = "extra_numbers", length = 20, nullable = false)
    private List<Integer> extraNumbers;

    @Column(name = "source", length = 20, nullable = false)
    private String source;

    @Column(name = "graded_at", secondPrecision = 3)
    private LocalDateTime gradedAt;

    @Column(name = "created_at", nullable = false, secondPrecision = 3)
    private LocalDateTime createdAt;

    public void markGraded(final LocalDateTime at) {
        gradedAt = at;
    }
}

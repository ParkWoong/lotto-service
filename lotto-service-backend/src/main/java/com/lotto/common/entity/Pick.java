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
@Table(name = "pick")
public class Pick {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "game", length = 20, nullable = false)
    private String game;

    @Column(name = "draw_date", nullable = false)
    private LocalDate drawDate;

    @Convert(converter = NumberListConverter.class)
    @Column(name = "main_numbers", length = 40, nullable = false)
    private List<Integer> mainNumbers;

    @Convert(converter = NumberListConverter.class)
    @Column(name = "extra_numbers", length = 20)
    private List<Integer> extraNumbers;

    @Column(name = "algorithm", length = 20, nullable = false)
    private String algorithm;

    @Column(name = "strategy_id")
    private Long strategyId;

    @Column(name = "prize_rank")
    private Byte prizeRank;

    @Column(name = "matched_main")
    private Byte matchedMain;

    @Column(name = "matched_extra")
    private Byte matchedExtra;

    @Column(name = "created_at", nullable = false, secondPrecision = 3)
    private LocalDateTime createdAt;

    public void recordGrade(final byte rank, final byte main, final byte extra) {
        prizeRank = rank;
        matchedMain = main;
        matchedExtra = extra;
    }
}

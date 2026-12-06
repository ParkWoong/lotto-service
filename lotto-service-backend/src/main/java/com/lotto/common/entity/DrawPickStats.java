package com.lotto.common.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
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
@Table(name = "draw_pick_stats")
public class DrawPickStats {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "game", length = 20, nullable = false)
    private String game;

    @Column(name = "draw_date", nullable = false)
    private LocalDate drawDate;

    @Column(name = "algorithm", length = 20, nullable = false)
    private String algorithm;

    @Column(name = "prize_rank", nullable = false)
    private byte prizeRank;

    @Column(name = "pick_count", nullable = false)
    private int pickCount;

    @Column(name = "matched_main_sum", nullable = false)
    private int matchedMainSum;

    @Column(name = "matched_extra_sum", nullable = false)
    private int matchedExtraSum;

    @Column(name = "created_at", nullable = false, secondPrecision = 3)
    private LocalDateTime createdAt;

    public void recordMatch(final int main, final int extra) {
        pickCount++;
        matchedMainSum += main;
        matchedExtraSum += extra;
    }
}

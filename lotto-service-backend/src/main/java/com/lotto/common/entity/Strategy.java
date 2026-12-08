package com.lotto.common.entity;

import java.math.BigDecimal;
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
@Table(name = "strategy")
public class Strategy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "game", length = 20, nullable = false)
    private String game;

    @Column(name = "draw_date", nullable = false)
    private LocalDate drawDate;

    @Column(name = "cold_weight", precision = 4, scale = 3, nullable = false)
    private BigDecimal coldWeight;

    @Column(name = "hot_weight", precision = 4, scale = 3, nullable = false)
    private BigDecimal hotWeight;

    @Column(name = "recent_window", nullable = false)
    private short recentWindow;

    @Column(name = "reason", length = 300)
    private String reason;

    @Column(name = "reason_ja", length = 600)
    private String reasonJa;

    @Column(name = "reason_en", length = 600)
    private String reasonEn;

    @Column(name = "model", length = 60, nullable = false)
    private String model;

    @Column(name = "fallback", nullable = false)
    private boolean fallback;

    @Column(name = "fallback_reason", length = 30)
    private String fallbackReason;

    @Column(name = "replay_draws")
    private Integer replayDraws;

    @Column(name = "arm_hit_rate", precision = 7, scale = 6)
    private BigDecimal armHitRate;

    @Column(name = "random_hit_rate", precision = 7, scale = 6)
    private BigDecimal randomHitRate;

    @Column(name = "total_duration_ms")
    private Integer totalDurationMs;

    @Column(name = "load_duration_ms")
    private Integer loadDurationMs;

    @Column(name = "eval_count")
    private Integer evalCount;

    @Column(name = "score_avg_main", precision = 5, scale = 3)
    private BigDecimal scoreAvgMain;

    @Column(name = "score_avg_extra", precision = 5, scale = 3)
    private BigDecimal scoreAvgExtra;

    @Column(name = "score_best_rank")
    private Byte scoreBestRank;

    @Column(name = "scored_at", secondPrecision = 3)
    private LocalDateTime scoredAt;

    @Column(name = "created_at", nullable = false, secondPrecision = 3)
    private LocalDateTime createdAt;

    public void updateExplanation(final String reason, final String reasonJa, final String reasonEn) {
        this.reason = reason;
        this.reasonJa = reasonJa;
        this.reasonEn = reasonEn;
    }

    public void recordScore(
            final BigDecimal main, final BigDecimal extra, final byte bestRank, final LocalDateTime at) {
        scoreAvgMain = main;
        scoreAvgExtra = extra;
        scoreBestRank = bestRank;
        scoredAt = at;
    }
}

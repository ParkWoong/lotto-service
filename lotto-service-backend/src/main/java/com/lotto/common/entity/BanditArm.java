package com.lotto.common.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "bandit_arm")
public class BanditArm {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "game", length = 20, nullable = false)
    private String game;

    @Column(name = "cold_weight", precision = 4, scale = 3, nullable = false)
    private BigDecimal coldWeight;

    @Column(name = "hot_weight", precision = 4, scale = 3, nullable = false)
    private BigDecimal hotWeight;

    @Column(name = "recent_window", nullable = false)
    private short recentWindow;

    @Column(name = "hits", nullable = false)
    private long hits;

    @Column(name = "misses", nullable = false)
    private long misses;

    @Column(name = "updated_at", nullable = false, secondPrecision = 3)
    private LocalDateTime updatedAt;

    public BanditArm(final String game, final BigDecimal coldWeight, final BigDecimal hotWeight,
                     final short recentWindow, final LocalDateTime updatedAt) {
        this.game = game;
        this.coldWeight = coldWeight;
        this.hotWeight = hotWeight;
        this.recentWindow = recentWindow;
        this.updatedAt = updatedAt;
    }

    public void record(final long hits, final long misses, final LocalDateTime at) {
        this.hits += hits;
        this.misses += misses;
        this.updatedAt = at;
    }

    public long trials() {
        return hits + misses;
    }

    public double hitRate() {
        return trials() == 0 ? 0 : (double) hits / trials();
    }
}

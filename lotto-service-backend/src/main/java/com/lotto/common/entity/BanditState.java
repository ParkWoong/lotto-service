package com.lotto.common.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Entity
@Table(name = "bandit_state")
public class BanditState {

    @Id
    @Column(name = "game", length = 20, nullable = false)
    private String game;

    @Column(name = "rule_valid_from", nullable = false)
    private LocalDate ruleValidFrom;

    @Column(name = "grid_signature", length = 64, columnDefinition = "CHAR(64)", nullable = false)
    private String gridSignature;

    @Column(name = "last_draw_date")
    private LocalDate lastDrawDate;

    @Column(name = "updated_at", nullable = false, secondPrecision = 3)
    private LocalDateTime updatedAt;
}

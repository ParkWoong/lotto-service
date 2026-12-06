package com.lotto.common.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "ai_status")
public class AiStatus {

    @Id
    @Column(name = "id")
    private Byte id;

    @Column(name = "consecutive_failures", nullable = false)
    private int consecutiveFailures;

    @Column(name = "last_success_at", secondPrecision = 3)
    private LocalDateTime lastSuccessAt;

    @Column(name = "last_failure_at", secondPrecision = 3)
    private LocalDateTime lastFailureAt;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "alerted_at", secondPrecision = 3)
    private LocalDateTime alertedAt;

    @Column(name = "updated_at", nullable = false, secondPrecision = 3)
    private LocalDateTime updatedAt;

    public void recordSuccess(final LocalDateTime at) {
        consecutiveFailures = 0;
        lastSuccessAt = at;
        lastError = null;
        alertedAt = null;
        updatedAt = at;
    }

    public void recordFailure(final LocalDateTime at, final String error) {
        consecutiveFailures++;
        lastFailureAt = at;
        lastError = error;
        updatedAt = at;
    }

    public void markAlerted(final LocalDateTime at) {
        alertedAt = at;
    }
}

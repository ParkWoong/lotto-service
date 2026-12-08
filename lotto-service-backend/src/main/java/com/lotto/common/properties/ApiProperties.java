package com.lotto.common.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Positive;

@Validated
@ConfigurationProperties("lotto.api")
public record ApiProperties(
        String adminTokenHeader, String adminToken, String adminPathPattern,
        @Positive int drawStatsDefaultLimit, @Positive int drawStatsMaxLimit, Path path) {

    @Override
    public String toString() {
        return "ApiProperties[adminTokenHeader=" + adminTokenHeader + ", adminPathPattern=" + adminPathPattern
                + ", path=" + path + "]";
    }

    public record Path(
            String games,
            String drawStats,
            String aiStats,
            String latestDraw,
            String drawByDate,
            String drawDates,
            String picks,
            String recommendations,
            String adminCollect,
            String adminBatch,
            String adminDraws,
            String adminCollectStatus,
            String japan,
            String usa,
            String korea,
            String australia,
            String adminChatMessage,
            String adminChatBans) {
    }
}

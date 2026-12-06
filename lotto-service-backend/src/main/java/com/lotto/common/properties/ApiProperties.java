package com.lotto.common.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("lotto.api")
public record ApiProperties(String adminTokenHeader, String adminToken, String adminPathPattern, Path path) {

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
            String picks,
            String recommendations,
            String adminCollect,
            String adminDraws,
            String adminCollectStatus) {
    }
}

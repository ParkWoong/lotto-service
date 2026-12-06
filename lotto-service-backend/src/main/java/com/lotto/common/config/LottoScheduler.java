package com.lotto.common.config;

import com.lotto.common.service.LottoBatchService;
import com.lotto.common.service.StatsService;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import lombok.RequiredArgsConstructor;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "lotto.scheduler", name = "enabled", havingValue = "true")
@EnableScheduling
@RequiredArgsConstructor
public class LottoScheduler {

    private final LottoBatchService batch;
    private final StatsService stats;

    @Scheduled(cron = "${lotto.scheduler.batch-cron}", zone = "${lotto.scheduler.zone}")
    public void runBatch() {
        batch.runOnce();
    }

    @Scheduled(cron = "${lotto.scheduler.cleanup-cron}", zone = "${lotto.scheduler.zone}")
    public void cleanup() {
        stats.cleanup();
    }
}

package com.loanflow.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

import static com.loanflow.config.CacheConfig.DASHBOARD_STATS;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "loanflow.sla", name = "scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class SlaMonitorJob {

    private final SlaService slaService;

    /** Every 30 minutes by default (loanflow.sla.cron). */
    @Scheduled(cron = "${loanflow.sla.cron:0 */30 * * * *}")
    @CacheEvict(value = DASHBOARD_STATS, allEntries = true)
    public void run() {
        slaService.checkBreaches(Instant.now());
    }
}

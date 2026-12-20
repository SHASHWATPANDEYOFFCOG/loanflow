package com.loanflow.event;

import com.loanflow.service.NotificationDispatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Baseline path (PERF_BASELINE=true only): notifications are sent inline on the request thread,
 * which is how the approve endpoint behaved before the async optimisation. Kept so the
 * before/after numbers in PERFORMANCE.md can be reproduced.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "loanflow.performance", name = "baseline-mode", havingValue = "true")
public class SyncLoanNotificationListener {

    private final NotificationDispatcher dispatcher;

    @EventListener
    public void onStatusChanged(LoanStatusChangedEvent event) {
        dispatcher.dispatch(event);
    }
}

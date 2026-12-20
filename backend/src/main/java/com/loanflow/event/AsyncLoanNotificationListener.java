package com.loanflow.event;

import com.loanflow.service.NotificationDispatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Optimised path: email + in-app notification run on the notification pool, after the transition
 * has committed. The approve/reject API returns without waiting for SMTP, and no notification is
 * ever sent for a transition that rolled back.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "loanflow.performance", name = "baseline-mode", havingValue = "false", matchIfMissing = true)
public class AsyncLoanNotificationListener {

    private final NotificationDispatcher dispatcher;

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onStatusChanged(LoanStatusChangedEvent event) {
        dispatcher.dispatch(event);
    }
}

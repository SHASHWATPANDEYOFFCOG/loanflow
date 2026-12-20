package com.loanflow.event;

import com.loanflow.entity.LoanStatus;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Published after every workflow transition. Carries plain values (no entities) so listeners on
 * other threads never touch a closed persistence context.
 */
public record LoanStatusChangedEvent(
        Long applicationId,
        String applicationNumber,
        Long applicantId,
        String applicantEmail,
        String applicantName,
        LoanStatus fromStatus,
        LoanStatus toStatus,
        String comment,
        String rejectionReasonCode,
        Long assignedOfficerId,
        Long changedById,
        BigDecimal amount,
        boolean requiresManagerApproval,
        Instant expectedDecisionAt,
        Instant occurredAt) {
}

package com.loanflow.repository;

import com.loanflow.entity.LoanStatus;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

/** Filters for list views. Every field is optional; null means "do not filter on this". */
@Builder
public record LoanSearchCriteria(
        Set<LoanStatus> statuses,
        Long productId,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        Instant createdFrom,
        Instant createdTo,
        String query,
        Long applicantId,
        Long assignedOfficerId,
        Boolean unassignedOnly,
        Boolean slaBreached,
        Instant slaDueFrom,
        Instant slaDueTo,
        boolean excludeDrafts) {
}

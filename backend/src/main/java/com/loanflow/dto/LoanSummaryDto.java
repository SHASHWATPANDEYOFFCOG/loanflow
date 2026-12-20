package com.loanflow.dto;

import com.loanflow.entity.LoanStatus;
import com.loanflow.entity.ScoreBand;

import java.math.BigDecimal;
import java.time.Instant;

/** Flat list-view row. Built by a single JPQL/Criteria projection, never by walking entity graphs. */
public record LoanSummaryDto(
        Long id,
        String applicationNumber,
        Long applicantId,
        String applicantName,
        String productName,
        BigDecimal amount,
        Integer tenureMonths,
        BigDecimal emi,
        LoanStatus status,
        Integer fairScore,
        ScoreBand fairScoreBand,
        Integer riskScore,
        Long assignedOfficerId,
        String assignedOfficerName,
        Instant createdAt,
        Instant submittedAt,
        Instant expectedDecisionAt,
        Instant slaDueAt,
        Boolean slaBreached) {
}

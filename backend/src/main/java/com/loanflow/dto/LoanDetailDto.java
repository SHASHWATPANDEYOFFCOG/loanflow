package com.loanflow.dto;

import com.loanflow.entity.EmploymentType;
import com.loanflow.entity.LoanStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record LoanDetailDto(
        Long id,
        String applicationNumber,
        LoanStatus status,
        LoanProductDto product,
        BigDecimal amount,
        int tenureMonths,
        BigDecimal interestRate,
        BigDecimal emi,
        String purpose,
        EmploymentType employmentType,
        String employerName,
        BigDecimal coApplicantIncome,
        Integer riskScore,
        ApplicantDto applicant,
        UserRefDto assignedOfficer,
        FairScoreDto fairScore,
        RejectionReasonDto rejectionReason,
        StatementSummaryDto statement,
        List<DocumentDto> documents,
        EligibilityResponse eligibility,
        boolean requiresManagerApproval,
        List<String> allowedActions,
        Instant createdAt,
        Instant submittedAt,
        Instant decidedAt,
        Instant statusChangedAt,
        Instant expectedDecisionAt,
        Instant slaDueAt,
        boolean slaBreached) {
}

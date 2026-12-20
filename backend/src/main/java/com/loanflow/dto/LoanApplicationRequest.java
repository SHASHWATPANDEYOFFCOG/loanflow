package com.loanflow.dto;

import com.loanflow.entity.EmploymentType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record LoanApplicationRequest(
        @NotNull Long productId,
        @NotNull @DecimalMin("1000") @Digits(integer = 13, fraction = 2) BigDecimal amount,
        @Min(1) @Max(480) int tenureMonths,
        @Size(max = 500) String purpose,
        EmploymentType employmentType,
        @Size(max = 120) String employerName,
        @DecimalMin("0.0") @Digits(integer = 13, fraction = 2) BigDecimal coApplicantIncome,
        @DecimalMin("0.0") @Digits(integer = 13, fraction = 2) BigDecimal monthlyIncome) {
}

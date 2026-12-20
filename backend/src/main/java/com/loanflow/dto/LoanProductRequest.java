package com.loanflow.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record LoanProductRequest(
        @NotBlank @Size(max = 60) String name,
        @Size(max = 500) String description,
        @NotNull @DecimalMin("0.0") @DecimalMax("40.0") BigDecimal interestRate,
        @NotNull @DecimalMin("1000") BigDecimal minAmount,
        @NotNull @DecimalMin("1000") BigDecimal maxAmount,
        @Min(1) @Max(480) int minTenureMonths,
        @Min(1) @Max(480) int maxTenureMonths,
        boolean active) {

    @AssertTrue(message = "Maximum amount must be greater than or equal to minimum amount")
    public boolean isAmountRangeValid() {
        return minAmount == null || maxAmount == null || maxAmount.compareTo(minAmount) >= 0;
    }

    @AssertTrue(message = "Maximum tenure must be greater than or equal to minimum tenure")
    public boolean isTenureRangeValid() {
        return maxTenureMonths >= minTenureMonths;
    }
}

package com.loanflow.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record WhatIfRequest(
        @NotNull Long applicationId,
        @NotNull @DecimalMin("1000") BigDecimal amount,
        @Min(1) @Max(480) int tenureMonths,
        @DecimalMin("0.0") BigDecimal coApplicantIncome) {
}

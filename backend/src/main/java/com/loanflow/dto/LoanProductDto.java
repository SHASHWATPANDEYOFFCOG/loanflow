package com.loanflow.dto;

import java.math.BigDecimal;

public record LoanProductDto(Long id, String name, String description, BigDecimal interestRate, BigDecimal minAmount,
                             BigDecimal maxAmount, int minTenureMonths, int maxTenureMonths, boolean active) {
}

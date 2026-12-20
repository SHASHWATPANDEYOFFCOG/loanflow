package com.loanflow.dto;

import java.math.BigDecimal;

public record EligibilityResponse(boolean eligible, BigDecimal emi, BigDecimal monthlyIncome, BigDecimal maxAllowedEmi,
                                  BigDecimal emiToIncomeRatio, int riskScore, String riskLevel, String message) {
}

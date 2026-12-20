package com.loanflow.dto;

import java.math.BigDecimal;
import java.util.List;

public record EmiResponse(BigDecimal principal, BigDecimal annualRate, int tenureMonths, BigDecimal emi,
                          BigDecimal totalInterest, BigDecimal totalPayment, List<EmiScheduleRow> schedule) {
}

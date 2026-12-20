package com.loanflow.dto;

import java.math.BigDecimal;

public record EmiScheduleRow(int month, BigDecimal emi, BigDecimal principal, BigDecimal interest, BigDecimal balance) {
}

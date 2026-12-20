package com.loanflow.scoring;

import com.loanflow.entity.TransactionDirection;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ParsedTransaction(LocalDate date, String description, BigDecimal amount, TransactionDirection direction,
                                BigDecimal balance) {
}

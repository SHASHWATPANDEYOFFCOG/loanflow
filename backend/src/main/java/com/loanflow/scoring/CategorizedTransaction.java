package com.loanflow.scoring;

import com.loanflow.entity.TransactionCategory;
import com.loanflow.entity.TransactionDirection;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CategorizedTransaction(LocalDate date, String description, BigDecimal amount,
                                     TransactionDirection direction, BigDecimal balance,
                                     TransactionCategory category) {

    public static CategorizedTransaction of(ParsedTransaction t, TransactionCategory category) {
        return new CategorizedTransaction(t.date(), t.description(), t.amount(), t.direction(), t.balance(), category);
    }
}

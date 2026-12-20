package com.loanflow.entity;

import java.util.EnumSet;
import java.util.Set;

public enum TransactionCategory {
    SALARY, GIG_INCOME, UPI_INCOME, RENT, UTILITY, EMI, SAVINGS_INVESTMENT, BETTING, BOUNCE_PENALTY, OTHER;

    public static final Set<TransactionCategory> INCOME = EnumSet.of(SALARY, GIG_INCOME, UPI_INCOME);
    public static final Set<TransactionCategory> BILLS = EnumSet.of(RENT, UTILITY);

    public boolean isIncome() {
        return INCOME.contains(this);
    }

    /** Which direction of money movement this category can apply to. */
    public TransactionDirection direction() {
        return isIncome() ? TransactionDirection.CREDIT : TransactionDirection.DEBIT;
    }
}

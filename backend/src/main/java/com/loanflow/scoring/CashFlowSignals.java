package com.loanflow.scoring;

import java.math.BigDecimal;
import java.util.List;

/**
 * Behavioural signals derived from a bank statement. Deliberately contains only money-flow facts:
 * no demographic or location data exists anywhere in the scoring path.
 */
public record CashFlowSignals(
        BigDecimal averageMonthlyIncome,
        BigDecimal averageMonthlySpend,
        BigDecimal averageMonthlyExistingEmi,
        double incomeCoefficientOfVariation,
        int incomeMonths,
        int observedMonths,
        int billPaymentMonths,
        double savingsRatio,
        double existingEmiBurden,
        int bounceCount,
        double riskySpendRatio,
        List<MonthlyCashFlow> months) {

    public record MonthlyCashFlow(String month, BigDecimal income, BigDecimal spend, boolean billsPaid, int bounces) {}
}

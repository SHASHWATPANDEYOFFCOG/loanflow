package com.loanflow.scoring;

import java.math.BigDecimal;

/**
 * The complete input to the FairScore model. By design it has no field for gender, religion,
 * caste, marital status, pincode or any other protected or proxy attribute; FairnessTest fails
 * the build if one is ever added.
 */
public record ScoringInput(
        BigDecimal averageMonthlyIncome,
        double incomeCoefficientOfVariation,
        int incomeMonths,
        int observedMonths,
        int billPaymentMonths,
        double savingsRatio,
        double existingEmiBurden,
        BigDecimal averageMonthlyExistingEmi,
        int bounceCount,
        double riskySpendRatio,
        BigDecimal proposedEmi,
        BigDecimal coApplicantIncome) {

    public static ScoringInput of(CashFlowSignals s, BigDecimal proposedEmi, BigDecimal coApplicantIncome) {
        return new ScoringInput(s.averageMonthlyIncome(), s.incomeCoefficientOfVariation(), s.incomeMonths(),
                s.observedMonths(), s.billPaymentMonths(), s.savingsRatio(), s.existingEmiBurden(),
                s.averageMonthlyExistingEmi(), s.bounceCount(), s.riskySpendRatio(),
                proposedEmi == null ? BigDecimal.ZERO : proposedEmi,
                coApplicantIncome == null ? BigDecimal.ZERO : coApplicantIncome);
    }

    /** Canonical, order-stable text form used for the audit input hash. */
    public String canonical() {
        return String.join("|",
                plain(averageMonthlyIncome), Double.toString(incomeCoefficientOfVariation), Integer.toString(incomeMonths),
                Integer.toString(observedMonths), Integer.toString(billPaymentMonths), Double.toString(savingsRatio),
                Double.toString(existingEmiBurden), plain(averageMonthlyExistingEmi), Integer.toString(bounceCount),
                Double.toString(riskySpendRatio), plain(proposedEmi), plain(coApplicantIncome));
    }

    private static String plain(BigDecimal v) {
        return v == null ? "0" : v.stripTrailingZeros().toPlainString();
    }
}

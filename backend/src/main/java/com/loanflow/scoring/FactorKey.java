package com.loanflow.scoring;

public enum FactorKey {
    INCOME_LEVEL("Average monthly income"),
    INCOME_STABILITY("Income stability"),
    INCOME_CONSISTENCY("Income consistency"),
    BILL_REGULARITY("Bill payment regularity"),
    SAVINGS_RATIO("Savings ratio"),
    EXISTING_EMI_BURDEN("Existing EMI burden"),
    BOUNCES("Payment bounces"),
    RISKY_SPEND("Risky spending"),
    NEW_EMI_AFFORDABILITY("New EMI affordability");

    private final String label;

    FactorKey(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}

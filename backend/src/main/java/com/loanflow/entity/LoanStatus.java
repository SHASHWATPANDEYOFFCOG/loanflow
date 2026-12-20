package com.loanflow.entity;

import java.util.EnumSet;
import java.util.Set;

public enum LoanStatus {
    DRAFT, SUBMITTED, UNDER_REVIEW, MORE_INFO_REQUIRED, OFFICER_APPROVED, MANAGER_APPROVED, DISBURSED, REJECTED;

    /** Statuses where the bank (not the applicant) owes the next action. */
    public static final Set<LoanStatus> IN_BANK_QUEUE = EnumSet.of(SUBMITTED, UNDER_REVIEW, OFFICER_APPROVED, MANAGER_APPROVED);

    /** Statuses that represent a positive credit decision. */
    public static final Set<LoanStatus> APPROVED = EnumSet.of(OFFICER_APPROVED, MANAGER_APPROVED, DISBURSED);

    public boolean isTerminal() {
        return this == DISBURSED || this == REJECTED;
    }
}

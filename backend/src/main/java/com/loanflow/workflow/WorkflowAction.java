package com.loanflow.workflow;

import com.loanflow.entity.LoanStatus;

/** UI-facing names for transitions, so the frontend never has to know the state machine. */
public enum WorkflowAction {
    SUBMIT, PICK_UP, APPROVE, REJECT, REQUEST_INFO, DISBURSE;

    public static WorkflowAction forTarget(LoanStatus target) {
        return switch (target) {
            case SUBMITTED -> SUBMIT;
            case UNDER_REVIEW -> PICK_UP;
            case OFFICER_APPROVED, MANAGER_APPROVED -> APPROVE;
            case REJECTED -> REJECT;
            case MORE_INFO_REQUIRED -> REQUEST_INFO;
            case DISBURSED -> DISBURSE;
            case DRAFT -> throw new IllegalArgumentException("No action leads back to DRAFT");
        };
    }
}

package com.loanflow.exception;

import com.loanflow.entity.LoanStatus;
import org.springframework.http.HttpStatus;

public class InvalidStatusTransitionException extends LoanFlowException {

    public InvalidStatusTransitionException(LoanStatus from, LoanStatus to) {
        this(from, to, "Cannot move an application from " + from + " to " + to);
    }

    public InvalidStatusTransitionException(LoanStatus from, LoanStatus to, String message) {
        super(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION", message);
    }
}

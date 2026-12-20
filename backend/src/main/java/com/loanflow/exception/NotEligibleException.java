package com.loanflow.exception;

import org.springframework.http.HttpStatus;

public class NotEligibleException extends LoanFlowException {

    public NotEligibleException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "NOT_ELIGIBLE", message);
    }
}

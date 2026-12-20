package com.loanflow.exception;

import org.springframework.http.HttpStatus;

public class BusinessRuleException extends LoanFlowException {

    public BusinessRuleException(String code, String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
    }
}

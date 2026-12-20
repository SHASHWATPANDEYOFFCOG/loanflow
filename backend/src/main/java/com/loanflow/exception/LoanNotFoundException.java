package com.loanflow.exception;

import org.springframework.http.HttpStatus;

public class LoanNotFoundException extends LoanFlowException {

    public LoanNotFoundException(Long id) {
        super(HttpStatus.NOT_FOUND, "LOAN_NOT_FOUND", "Loan application " + id + " was not found");
    }
}

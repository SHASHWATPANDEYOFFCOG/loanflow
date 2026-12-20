package com.loanflow.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends LoanFlowException {

    public ResourceNotFoundException(String resource, Object id) {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", resource + " " + id + " was not found");
    }
}

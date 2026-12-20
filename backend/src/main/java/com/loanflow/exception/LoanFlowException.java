package com.loanflow.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Base type for domain errors; each subclass maps to one HTTP status and a stable error code. */
@Getter
public abstract class LoanFlowException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    protected LoanFlowException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
}

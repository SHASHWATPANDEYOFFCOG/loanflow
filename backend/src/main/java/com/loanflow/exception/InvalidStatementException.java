package com.loanflow.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.List;

@Getter
public class InvalidStatementException extends LoanFlowException {

    private final List<String> details;

    public InvalidStatementException(String message) {
        this(message, List.of());
    }

    public InvalidStatementException(String message, List<String> details) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_STATEMENT", message);
        this.details = details;
    }
}

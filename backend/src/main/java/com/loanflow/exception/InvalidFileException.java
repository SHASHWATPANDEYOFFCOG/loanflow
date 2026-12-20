package com.loanflow.exception;

import org.springframework.http.HttpStatus;

public class InvalidFileException extends LoanFlowException {

    public InvalidFileException(String message) {
        super(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "INVALID_FILE", message);
    }
}

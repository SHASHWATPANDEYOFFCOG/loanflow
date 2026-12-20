package com.loanflow.exception;

import org.springframework.http.HttpStatus;

public class FileTooLargeException extends LoanFlowException {

    public FileTooLargeException(long maxBytes) {
        super(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE",
                "File exceeds the maximum allowed size of " + (maxBytes / (1024 * 1024)) + " MB");
    }
}

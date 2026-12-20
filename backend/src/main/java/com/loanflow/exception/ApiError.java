package com.loanflow.exception;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Consistent error body returned by every endpoint. */
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        Map<String, String> fieldErrors,
        List<String> details) {
}

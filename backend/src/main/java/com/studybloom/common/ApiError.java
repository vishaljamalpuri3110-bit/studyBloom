package com.studybloom.common;

import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.Map;

public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        Map<String, String> fieldErrors
) {
    public static ApiError of(HttpStatus status, String code, String message) {
        return new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), code, message, Map.of());
    }

    public static ApiError validation(String message, Map<String, String> fieldErrors) {
        return new ApiError(
                Instant.now(),
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                "VALIDATION_ERROR",
                message,
                fieldErrors
        );
    }
}

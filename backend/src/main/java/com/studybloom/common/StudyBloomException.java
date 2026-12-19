package com.studybloom.common;

import org.springframework.http.HttpStatus;

public class StudyBloomException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public StudyBloomException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public static StudyBloomException badRequest(String code, String message) {
        return new StudyBloomException(HttpStatus.BAD_REQUEST, code, message);
    }

    public static StudyBloomException unauthorized(String message) {
        return new StudyBloomException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message);
    }

    public static StudyBloomException forbidden(String message) {
        return new StudyBloomException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    public static StudyBloomException notFound(String message) {
        return new StudyBloomException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public static StudyBloomException conflict(String code, String message) {
        return new StudyBloomException(HttpStatus.CONFLICT, code, message);
    }

    public static StudyBloomException rateLimited(String message) {
        return new StudyBloomException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", message);
    }
}

package com.codeanywhere.exception;

import org.springframework.http.HttpStatus;

public class AiServiceException extends RuntimeException {
    private final HttpStatus status;
    private final String errorType;

    public AiServiceException(HttpStatus status, String errorType, String message) {
        super(message);
        this.status = status;
        this.errorType = errorType;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorType() {
        return errorType;
    }
}

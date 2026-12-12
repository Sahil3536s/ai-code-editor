package com.codeanywhere.exception;

public class ExecutionValidationException extends RuntimeException {
    private final String errorType;

    public ExecutionValidationException(String errorType, String message) {
        super(message);
        this.errorType = errorType;
    }

    public String getErrorType() {
        return errorType;
    }
}

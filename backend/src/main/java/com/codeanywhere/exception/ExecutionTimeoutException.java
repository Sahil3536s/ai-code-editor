package com.codeanywhere.exception;

public class ExecutionTimeoutException extends RuntimeException {
    private final long timeoutMs;

    public ExecutionTimeoutException(String message, long timeoutMs) {
        super(message);
        this.timeoutMs = timeoutMs;
    }

    public long getTimeoutMs() {
        return timeoutMs;
    }
}

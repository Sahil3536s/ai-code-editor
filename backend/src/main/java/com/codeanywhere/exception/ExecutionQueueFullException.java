package com.codeanywhere.exception;

public class ExecutionQueueFullException extends RuntimeException {
    public ExecutionQueueFullException(String message) {
        super(message);
    }
}

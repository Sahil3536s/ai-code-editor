package com.codeanywhere.exception;

public class PistonUnavailableException extends RuntimeException {
    public PistonUnavailableException(String message) {
        super(message);
    }

    public PistonUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}

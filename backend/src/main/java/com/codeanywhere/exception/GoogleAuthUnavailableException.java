package com.codeanywhere.exception;

public class GoogleAuthUnavailableException extends RuntimeException {
    public GoogleAuthUnavailableException(String message) {
        super(message);
    }

    public GoogleAuthUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}

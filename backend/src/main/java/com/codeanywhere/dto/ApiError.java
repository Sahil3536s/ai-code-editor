package com.codeanywhere.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        boolean success,
        int status,
        String errorType,
        String error,
        String path,
        Instant timestamp
) {
    public static ApiError of(int status, String errorType, String error, String path) {
        return new ApiError(false, status, errorType, error, path, Instant.now());
    }
}

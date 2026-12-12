package com.codeanywhere.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ExecutionResponse(
        String executionId,
        String language,
        int exitCode,
        String stdout,
        String stderr,
        boolean timedOut,
        long durationMs,
        String engine,
        boolean success,
        String output,
        String error,
        String errorType,
        Long executionTime,
        Boolean dockerUnavailable
) {
    public static ExecutionResponse error(
            String errorType,
            String message,
            Boolean dockerUnavailable
    ) {
        return new ExecutionResponse(
                null,
                null,
                1,
                "",
                "",
                false,
                0L,
                null,
                false,
                "",
                message,
                errorType,
                0L,
                dockerUnavailable
        );
    }
}

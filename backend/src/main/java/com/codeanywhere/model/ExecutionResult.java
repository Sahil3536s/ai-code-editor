package com.codeanywhere.model;

public record ExecutionResult(
        String executionId,
        String language,
        int exitCode,
        String stdout,
        String stderr,
        boolean timedOut,
        long durationMs,
        String engine
) {
    public boolean isSuccess() {
        return exitCode == 0 && !timedOut;
    }
}

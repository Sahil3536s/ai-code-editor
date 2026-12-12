package com.codeanywhere.dto;

public record ExecutionRequest(
        String code,
        String language,
        String input
) {
    public String safeInput() {
        return input == null ? "" : input;
    }
}

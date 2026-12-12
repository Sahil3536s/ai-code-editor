package com.codeanywhere.dto;

public record AiRequest(
        String code,
        String language,
        String prompt,
        String errorOutput
) {
}

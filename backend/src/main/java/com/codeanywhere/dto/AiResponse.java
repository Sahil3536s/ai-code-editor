package com.codeanywhere.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AiResponse(
        boolean success,
        String action,
        String response,
        String model,
        String error
) {
    public static AiResponse ok(String action, String response, String model) {
        return new AiResponse(true, action, response, model, null);
    }

    public static AiResponse fail(String action, String error) {
        return new AiResponse(false, action, null, null, error);
    }
}

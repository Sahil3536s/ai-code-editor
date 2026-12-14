package com.codeanywhere.dto;

public record AuthProvidersResponse(GoogleProvider google) {
    public record GoogleProvider(boolean enabled, String clientId) {}
}

package com.codeanywhere.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "app.google")
public class GoogleAuthProperties {
    private String clientId = "";
    private String jwksUrl = "https://www.googleapis.com/oauth2/v3/certs";
    private int timeoutMs = 5000;

    public boolean isConfigured() {
        return clientId != null && !clientId.isBlank();
    }
}

package com.codeanywhere.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {
    private String secret = "";
    private long expirationSeconds = 86_400L;
    private String issuer = "codeanywhere";
}

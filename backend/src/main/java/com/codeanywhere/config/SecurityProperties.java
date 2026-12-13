package com.codeanywhere.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "app.security")
public class SecurityProperties {
    private boolean requireAuthForExecute = false;
    private boolean requireAuthForAi = false;
    private boolean swaggerEnabled = true;
}

package com.codeanywhere.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Data
@Configuration
@ConfigurationProperties(prefix = "app.piston")
public class PistonProperties {
    private String apiUrl = "https://emkc.org/api/v2/piston/execute";
    private String apiKey = "";
    private int timeoutMs = 15_000;

    @Bean(name = "pistonRestClient")
    public RestClient pistonRestClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Math.min(timeoutMs, 5_000));
        factory.setReadTimeout(timeoutMs);
        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }
}

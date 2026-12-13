package com.codeanywhere.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "app.execution")
public class ExecutionProperties {
    private long timeoutMs = 10_000L;
    private long maxQueueWaitMs = 5_000L;
    private int maxOutputBytes = 65_536;
    private int maxConcurrent = 5;
    private int maxQueueSize = 20;
    private int maxCodeBytes = 102_400;
    private int maxInputBytes = 8_192;
    private boolean pistonFallbackEnabled = true;

    /**
     * Optional URL of an isolated execution-worker instance (e.g., http://execution-worker:3002).
     * When set, the API backend delegates container execution over the internal network instead of
     * mounting /var/run/docker.sock locally.
     */
    private String workerUrl = "";
    private String workerToken = "";
    private boolean workerEnabled = false;
}

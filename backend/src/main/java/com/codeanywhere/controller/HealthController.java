package com.codeanywhere.controller;

import com.codeanywhere.config.DockerConfig;
import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.config.RateLimitFilter;
import com.codeanywhere.service.DockerExecutionService;
import com.codeanywhere.service.ExecutionService;
import com.codeanywhere.service.LanguageService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
public class HealthController {

    private final ExecutionService executionService;
    private final DockerExecutionService dockerExecutionService;
    private final LanguageService languageService;
    private final ExecutionProperties executionProperties;
    private final DockerConfig dockerConfig;
    private final RateLimitFilter.RateLimitProperties rateLimitProperties;
    private final Instant startedAt = Instant.now();

    public HealthController(
            ExecutionService executionService,
            DockerExecutionService dockerExecutionService,
            LanguageService languageService,
            ExecutionProperties executionProperties,
            DockerConfig dockerConfig,
            RateLimitFilter.RateLimitProperties rateLimitProperties
    ) {
        this.executionService = executionService;
        this.dockerExecutionService = dockerExecutionService;
        this.languageService = languageService;
        this.executionProperties = executionProperties;
        this.dockerConfig = dockerConfig;
        this.rateLimitProperties = rateLimitProperties;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        boolean dockerUp = dockerExecutionService.isDockerAvailable();
        double uptimeSeconds = ManagementFactory.getRuntimeMXBean().getUptime() / 1000.0;

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "ok");
        body.put("backend", "spring-boot");
        body.put("engine", dockerUp ? "docker" : (executionProperties.isPistonFallbackEnabled() ? "piston" : "unavailable"));
        body.put("dockerAvailable", dockerUp);
        body.put("pistonFallbackEnabled", executionProperties.isPistonFallbackEnabled());
        body.put("uptime", uptimeSeconds);
        body.put("startedAt", startedAt.toString());
        body.put("totalRequests", executionService.getTotalRequests());

        body.put("concurrency", Map.of(
                "running", executionService.getRunningCount(),
                "queued", executionService.getQueuedCount(),
                "max", executionProperties.getMaxConcurrent(),
                "maxQueueSize", executionProperties.getMaxQueueSize()
        ));

        Map<String, Object> limits = new LinkedHashMap<>();
        limits.put("timeoutMs", executionProperties.getTimeoutMs());
        limits.put("maxCodeBytes", executionProperties.getMaxCodeBytes());
        limits.put("maxInputBytes", executionProperties.getMaxInputBytes());
        limits.put("maxOutputBytes", executionProperties.getMaxOutputBytes());
        limits.put("memory", dockerConfig.getMemoryLimit());
        limits.put("cpu", dockerConfig.getCpuLimit());
        limits.put("pids", dockerConfig.getPidsLimit());
        limits.put("openFiles", dockerConfig.getMaxOpenFiles());
        limits.put("tmpfsMb", dockerConfig.getTmpfsSizeMb());
        limits.put("containerUser", dockerConfig.getUid() + ":" + dockerConfig.getGid());
        body.put("limits", limits);

        body.put("rateLimit", Map.of(
                "executePerMin", rateLimitProperties.getExecutePerMinute(),
                "generalPerMin", rateLimitProperties.getGeneralPerMinute(),
                "aiPerMin", rateLimitProperties.getAiPerMinute()
        ));

        body.put("supportedLanguages", languageService.getSupportedLanguageKeys());
        return body;
    }

    @GetMapping(value = "/", produces = MediaType.TEXT_HTML_VALUE)
    public String statusPage() {
        String langs = languageService.getSupportedLanguages().stream()
                .map(l -> "<li><code>" + l.key() + "</code> — " + l.label() + "</li>")
                .collect(Collectors.joining("\n"));

        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8"/>
                  <title>CodeAnywhere — Spring Boot Execution Backend</title>
                  <style>
                    body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif; background: #0a0e1a; color: #f1f5f9; padding: 32px; }
                    .card { max-width: 760px; margin: 24px auto; background: #131832; border: 1px solid #1e293b; border-radius: 14px; padding: 28px; }
                    h1 { margin-top: 0; }
                    code { background: #1e293b; padding: 2px 6px; border-radius: 4px; color: #38bdf8; }
                    pre { background: #0a0e1a; border: 1px solid #1e293b; padding: 14px; border-radius: 8px; overflow-x: auto; color: #94a3b8; }
                  </style>
                </head>
                <body>
                  <div class="card">
                    <h1>CodeAnywhere — Spring Boot 3 Backend</h1>
                    <p>Java 21 + Spring Boot isolated Docker execution &amp; Gemini AI server is running.</p>
                    <pre>GET  /api/health
GET  /api/languages
POST /api/execute
POST /api/ai/chat | /explain | /debug | /optimize | /generate-tests</pre>
                    <h3>Supported Server Languages</h3>
                    <ul>""" + langs + """
                    </ul>
                  </div>
                </body>
                </html>
                """;
    }
}

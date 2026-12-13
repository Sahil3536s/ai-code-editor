package com.codeanywhere.controller;

import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.dto.ExecutionRequest;
import com.codeanywhere.dto.ExecutionResponse;
import com.codeanywhere.exception.DockerUnavailableException;
import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.model.LanguageConfig;
import com.codeanywhere.service.DockerExecutionService;
import com.codeanywhere.util.ExecutionValidator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;

/**
 * Internal execution-worker API.
 * Enabled only on isolated execution worker nodes (app.execution.worker-enabled=true).
 * Protected by shared worker token and never exposed to the public Internet.
 */
@RestController
@RequestMapping("/internal")
@ConditionalOnProperty(prefix = "app.execution", name = "worker-enabled", havingValue = "true")
public class WorkerController {

    private final DockerExecutionService dockerExecutionService;
    private final ExecutionValidator validator;
    private final ExecutionProperties properties;

    public WorkerController(
            DockerExecutionService dockerExecutionService,
            ExecutionValidator validator,
            ExecutionProperties properties
    ) {
        this.dockerExecutionService = dockerExecutionService;
        this.validator = validator;
        this.properties = properties;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> workerHealth(
            @RequestHeader(value = "X-Worker-Token", required = false) String token
    ) {
        if (!isAuthorized(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(Map.of(
                "status", "ok",
                "mode", "worker",
                "dockerAvailable", dockerExecutionService.isAvailable()
        ));
    }

    @PostMapping("/execute")
    public ResponseEntity<ExecutionResponse> executeOnWorker(
            @RequestHeader(value = "X-Worker-Token", required = false) String token,
            @RequestBody WorkerExecuteRequest request
    ) {
        if (!isAuthorized(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ExecutionResponse.error("UNAUTHORIZED", "Invalid worker token.", null));
        }

        LanguageConfig lang = validator.validate(
                new ExecutionRequest(request.code(), request.language(), request.input())
        );
        String executionId = (request.executionId() != null && !request.executionId().isBlank())
                ? request.executionId()
                : UUID.randomUUID().toString();

        try {
            ExecutionResult result = dockerExecutionService.execute(
                    lang,
                    request.code(),
                    request.input() == null ? "" : request.input(),
                    executionId
            );
            boolean success = result.isSuccess();
            return ResponseEntity.ok(new ExecutionResponse(
                    result.executionId(),
                    result.language(),
                    result.exitCode(),
                    result.stdout(),
                    result.stderr(),
                    result.timedOut(),
                    result.durationMs(),
                    result.engine(),
                    success,
                    result.stdout(),
                    success ? null : result.stderr(),
                    success ? null : (result.timedOut() ? "TIMEOUT" : "RUNTIME_ERROR"),
                    result.durationMs(),
                    false
            ));
        } catch (DockerUnavailableException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ExecutionResponse.error("DOCKER_UNAVAILABLE", ex.getMessage(), true));
        }
    }

    private boolean isAuthorized(String token) {
        String expected = properties.getWorkerToken();
        if (expected == null || expected.isBlank()) {
            return false;
        }
        if (token == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                token.getBytes(StandardCharsets.UTF_8)
        );
    }

    public record WorkerExecuteRequest(
            String executionId,
            String language,
            String code,
            String input
    ) {}
}

package com.codeanywhere.service;

import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.dto.ExecutionResponse;
import com.codeanywhere.exception.DockerUnavailableException;
import com.codeanywhere.exception.ExecutionValidationException;
import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.model.LanguageConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;

@Slf4j
@Service
public class RemoteExecutionWorkerClient implements ExecutionWorker {

    private final ExecutionProperties executionProperties;
    private final RestClient workerRestClient;
    private final ObjectMapper objectMapper;

    @Autowired
    public RemoteExecutionWorkerClient(ExecutionProperties executionProperties, ObjectMapper objectMapper) {
        this(executionProperties, buildDefaultRestClient(executionProperties), objectMapper);
    }

    RemoteExecutionWorkerClient(
            ExecutionProperties executionProperties,
            RestClient workerRestClient,
            ObjectMapper objectMapper
    ) {
        this.executionProperties = executionProperties;
        this.workerRestClient = workerRestClient;
        this.objectMapper = objectMapper;
    }

    private static RestClient buildDefaultRestClient(ExecutionProperties executionProperties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3_000);
        factory.setReadTimeout((int) (executionProperties.getTimeoutMs() + 10_000L));
        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    public boolean isRemoteConfigured() {
        return executionProperties.getWorkerUrl() != null
                && !executionProperties.getWorkerUrl().isBlank();
    }

    @Override
    public ExecutionResult execute(
            LanguageConfig langConfig,
            String code,
            String stdinData,
            String executionId
    ) {
        String url = normalizeBaseUrl(executionProperties.getWorkerUrl()) + "/internal/execute";
        try {
            RestClient.RequestBodySpec req = workerRestClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON);

            if (executionProperties.getWorkerToken() != null && !executionProperties.getWorkerToken().isBlank()) {
                req = req.header("X-Worker-Token", executionProperties.getWorkerToken());
            }

            ExecutionResponse response = req
                    .body(Map.of(
                            "executionId", executionId,
                            "language", langConfig.id(),
                            "code", code,
                            "input", stdinData == null ? "" : stdinData
                    ))
                    .retrieve()
                    .body(ExecutionResponse.class);

            if (response == null) {
                throw new DockerUnavailableException("Execution worker returned an empty response.");
            }
            if (Boolean.TRUE.equals(response.dockerUnavailable())) {
                throw new DockerUnavailableException(response.error() != null
                        ? response.error()
                        : "Docker is unavailable on execution worker.");
            }

            return new ExecutionResult(
                    response.executionId() != null ? response.executionId() : executionId,
                    langConfig.id(),
                    response.exitCode(),
                    response.stdout() != null ? response.stdout() : "",
                    response.stderr() != null ? response.stderr() : "",
                    response.timedOut(),
                    response.durationMs(),
                    response.engine() != null ? response.engine() : "docker"
            );
        } catch (HttpClientErrorException ex) {
            int codeStatus = ex.getStatusCode().value();
            if (codeStatus == 400) {
                ExecutionResponse errBody = parseErrorBody(ex.getResponseBodyAsString());
                String errType = errBody != null && errBody.errorType() != null ? errBody.errorType() : "INVALID_REQUEST";
                String errMsg = errBody != null && errBody.error() != null ? errBody.error() : "Invalid execution request.";
                throw new ExecutionValidationException(errType, errMsg);
            }
            log.error("[worker-client:{}] Execution worker rejected request with HTTP {}", executionId, codeStatus);
            throw new IllegalStateException("Execution worker authentication or request failed (HTTP " + codeStatus + ").");
        } catch (HttpServerErrorException ex) {
            ExecutionResponse errBody = parseErrorBody(ex.getResponseBodyAsString());
            if (errBody != null && Boolean.TRUE.equals(errBody.dockerUnavailable())) {
                throw new DockerUnavailableException(errBody.error() != null
                        ? errBody.error()
                        : "Docker is unavailable on execution worker.");
            }
            log.warn("[worker-client:{}] Execution worker server error HTTP {}", executionId, ex.getStatusCode().value());
            throw new DockerUnavailableException("Remote execution worker returned HTTP " + ex.getStatusCode().value(), ex);
        } catch (RestClientException ex) {
            log.warn("[worker-client:{}] Remote execution worker unreachable: {}", executionId, ex.getMessage());
            throw new DockerUnavailableException("Remote execution worker is unavailable.", ex);
        }
    }

    private ExecutionResponse parseErrorBody(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(body, ExecutionResponse.class);
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public boolean isAvailable() {
        if (!isRemoteConfigured()) {
            return false;
        }
        String url = normalizeBaseUrl(executionProperties.getWorkerUrl()) + "/internal/health";
        try {
            RestClient.RequestHeadersSpec<?> req = workerRestClient.get().uri(url);
            if (executionProperties.getWorkerToken() != null && !executionProperties.getWorkerToken().isBlank()) {
                req = req.header("X-Worker-Token", executionProperties.getWorkerToken());
            }
            Map<String, Object> body = req.retrieve().body(Map.class);
            return body != null && Boolean.TRUE.equals(body.get("dockerAvailable"));
        } catch (Exception ex) {
            return false;
        }
    }

    private static String normalizeBaseUrl(String base) {
        String trimmed = base.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}

package com.codeanywhere.service;

import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.config.GeminiConfig;
import com.codeanywhere.dto.AiRequest;
import com.codeanywhere.dto.AiResponse;
import com.codeanywhere.exception.AiServiceException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class GeminiService {

    private final RestClient geminiRestClient;
    private final GeminiConfig geminiConfig;
    private final ExecutionProperties executionProperties;

    public GeminiService(
            @Qualifier("geminiRestClient") RestClient geminiRestClient,
            GeminiConfig geminiConfig,
            ExecutionProperties executionProperties
    ) {
        this.geminiRestClient = geminiRestClient;
        this.geminiConfig = geminiConfig;
        this.executionProperties = executionProperties;
    }

    public AiResponse chat(AiRequest request) {
        validateCommon(request, true, false);
        String prompt = buildPrompt("chat", request);
        return invokeGemini("chat", prompt);
    }

    public AiResponse explain(AiRequest request) {
        validateCommon(request, false, true);
        String prompt = buildPrompt("explain", request);
        return invokeGemini("explain", prompt);
    }

    public AiResponse debug(AiRequest request) {
        validateCommon(request, false, true);
        String prompt = buildPrompt("debug", request);
        return invokeGemini("debug", prompt);
    }

    public AiResponse optimize(AiRequest request) {
        validateCommon(request, false, true);
        String prompt = buildPrompt("optimize", request);
        return invokeGemini("optimize", prompt);
    }

    public AiResponse generateTests(AiRequest request) {
        validateCommon(request, false, true);
        String prompt = buildPrompt("generate-tests", request);
        return invokeGemini("generate-tests", prompt);
    }

    private void validateCommon(AiRequest request, boolean requirePrompt, boolean requireCode) {
        if (request == null) {
            throw new AiServiceException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Request body is required.");
        }
        if (requirePrompt && (request.prompt() == null || request.prompt().isBlank())) {
            throw new AiServiceException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Missing `prompt` field.");
        }
        if (requireCode && (request.code() == null || request.code().isBlank())) {
            throw new AiServiceException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Missing `code` field.");
        }
        if (request.code() != null) {
            int codeBytes = request.code().getBytes(StandardCharsets.UTF_8).length;
            if (codeBytes > executionProperties.getMaxCodeBytes()) {
                throw new AiServiceException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_REQUEST",
                        "Code exceeds maximum allowed size of " + executionProperties.getMaxCodeBytes() + " bytes."
                );
            }
        }
        if (request.prompt() != null) {
            int promptBytes = request.prompt().getBytes(StandardCharsets.UTF_8).length;
            if (promptBytes > geminiConfig.getMaxPromptBytes()) {
                throw new AiServiceException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_REQUEST",
                        "Prompt exceeds maximum allowed size of " + geminiConfig.getMaxPromptBytes() + " bytes."
                );
            }
        }
    }

    String buildPrompt(String action, AiRequest request) {
        String lang = (request.language() != null && !request.language().isBlank())
                ? request.language().trim()
                : "plaintext";
        String code = request.code() != null ? request.code() : "";
        String userPrompt = request.prompt() != null ? request.prompt().trim() : "";
        String errorOutput = request.errorOutput() != null ? request.errorOutput().trim() : "";

        String instruction = switch (action) {
            case "explain" -> "Explain what the following " + lang + " code does clearly and concisely. " +
                    "Break down the key logic, inputs/outputs, and time/space complexity.";
            case "debug" -> "Analyze the following " + lang + " code for bugs, edge cases, and errors. " +
                    "Explain the root cause and provide corrected code.";
            case "optimize" -> "Review the following " + lang + " code and suggest performance, memory, " +
                    "and readability optimizations with an improved version.";
            case "generate-tests" -> "Write comprehensive unit tests for the following " + lang + " code, " +
                    "covering normal cases, edge cases, and boundary conditions.";
            default -> "You are an expert software engineering assistant inside CodeAnywhere IDE. " +
                    "Answer the user's question accurately and concisely based on their code.";
        };

        StringBuilder sb = new StringBuilder(instruction).append("\n\n");
        sb.append("Language: ").append(lang).append("\n");
        if (!code.isBlank()) {
            sb.append("Code:\n```").append(lang).append("\n").append(code).append("\n```\n\n");
        }
        if (!errorOutput.isBlank()) {
            sb.append("Observed Error / Output:\n```\n").append(errorOutput).append("\n```\n\n");
        }
        if (!userPrompt.isBlank()) {
            sb.append("User Request:\n").append(userPrompt);
        }
        return sb.toString();
    }

    private AiResponse invokeGemini(String action, String prompt) {
        String apiKey = geminiConfig.getApiKey();
        if (apiKey == null || apiKey.isBlank() || "PASTE_YOUR_GEMINI_API_KEY_HERE".equals(apiKey.trim())) {
            throw new AiServiceException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "AI_NOT_CONFIGURED",
                    "Gemini API key is not configured on the server."
            );
        }

        String model = geminiConfig.getModel();
        Map<String, Object> body = Map.of(
                "contents", List.of(
                        Map.of("parts", List.of(Map.of("text", prompt)))
                ),
                "generationConfig", Map.of("temperature", 0.4)
        );

        GeminiApiResponse response;
        try {
            response = geminiRestClient.post()
                    .uri("/models/{model}:generateContent", model)
                    .header("x-goog-api-key", apiKey.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(GeminiApiResponse.class);
        } catch (HttpStatusCodeException ex) {
            int statusCode = ex.getStatusCode().value();
            log.warn("Gemini API returned status {} for action {}", statusCode, action);
            if (statusCode == 429) {
                throw new AiServiceException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "AI_RATE_LIMITED",
                        "Gemini API rate limit reached. Please try again shortly."
                );
            }
            if (statusCode == 401 || statusCode == 403) {
                throw new AiServiceException(
                        HttpStatus.BAD_GATEWAY,
                        "AI_AUTH_ERROR",
                        "Gemini API authentication failed. Please verify server API key configuration."
                );
            }
            throw new AiServiceException(
                    HttpStatus.BAD_GATEWAY,
                    "AI_UPSTREAM_ERROR",
                    "Gemini AI service returned an error (" + statusCode + ")."
            );
        } catch (RestClientException ex) {
            log.warn("Gemini API communication failed for action {}: {}", action, ex.getMessage());
            throw new AiServiceException(
                    HttpStatus.BAD_GATEWAY,
                    "AI_UNAVAILABLE",
                    "Unable to reach Gemini AI service."
            );
        }

        String text = extractText(response);
        if (text == null || text.isBlank()) {
            throw new AiServiceException(
                    HttpStatus.BAD_GATEWAY,
                    "AI_EMPTY_RESPONSE",
                    "Gemini AI returned an empty response."
            );
        }

        return AiResponse.ok(action, text, model);
    }

    private String extractText(GeminiApiResponse response) {
        if (response == null || response.candidates() == null || response.candidates().isEmpty()) {
            return null;
        }
        Candidate first = response.candidates().get(0);
        if (first == null || first.content() == null || first.content().parts() == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (Part part : first.content().parts()) {
            if (part != null && part.text() != null) {
                sb.append(part.text());
            }
        }
        return sb.toString();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GeminiApiResponse(List<Candidate> candidates) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Candidate(Content content) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Content(List<Part> parts) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Part(String text) {}
}

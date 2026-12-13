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
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class GeminiService {

    private static final String RESPONSE_TRUNCATION_NOTICE = "\n\n[AI response truncated — exceeded maximum response size]";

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
        return invokeGemini("chat", buildPrompt("chat", request));
    }

    public AiResponse explain(AiRequest request) {
        validateCommon(request, false, true);
        return invokeGemini("explain", buildPrompt("explain", request));
    }

    public AiResponse debug(AiRequest request) {
        validateCommon(request, false, true);
        return invokeGemini("debug", buildPrompt("debug", request));
    }

    public AiResponse optimize(AiRequest request) {
        validateCommon(request, false, true);
        return invokeGemini("optimize", buildPrompt("optimize", request));
    }

    public AiResponse generateTests(AiRequest request) {
        validateCommon(request, false, true);
        return invokeGemini("generate-tests", buildPrompt("generate-tests", request));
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
        if (request.errorOutput() != null) {
            int errBytes = request.errorOutput().getBytes(StandardCharsets.UTF_8).length;
            if (errBytes > geminiConfig.getMaxErrorBytes()) {
                throw new AiServiceException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_REQUEST",
                        "Error output exceeds maximum allowed size of " + geminiConfig.getMaxErrorBytes() + " bytes."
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
            log.warn("Gemini API returned HTTP {} for action={}", statusCode, action);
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
                    "Gemini AI service returned an upstream error (" + statusCode + ")."
            );
        } catch (RestClientException ex) {
            if (hasTimeoutCause(ex)) {
                log.warn("Gemini API request timed out for action={}", action);
                throw new AiServiceException(
                        HttpStatus.GATEWAY_TIMEOUT,
                        "AI_TIMEOUT",
                        "Gemini AI service timed out. Please try again."
                );
            }
            if (ex instanceof ResourceAccessException) {
                log.warn("Gemini API unreachable for action={}", action);
            } else {
                log.warn("Gemini API client error for action={}", action);
            }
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

        return AiResponse.ok(action, truncateResponse(text), model);
    }

    String truncateResponse(String text) {
        int maxBytes = Math.max(256, geminiConfig.getMaxResponseBytes());
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= maxBytes) {
            return text;
        }
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.IGNORE)
                .onUnmappableCharacter(CodingErrorAction.IGNORE);
        ByteBuffer bb = ByteBuffer.wrap(bytes, 0, maxBytes);
        CharBuffer cb = CharBuffer.allocate(maxBytes);
        decoder.decode(bb, cb, true);
        decoder.flush(cb);
        return cb.flip().toString() + RESPONSE_TRUNCATION_NOTICE;
    }

    private static boolean hasTimeoutCause(Throwable ex) {
        Throwable cur = ex;
        while (cur != null) {
            if (cur instanceof SocketTimeoutException || cur instanceof HttpTimeoutException) {
                return true;
            }
            String msg = cur.getMessage();
            if (msg != null && msg.toLowerCase().contains("timed out")) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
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

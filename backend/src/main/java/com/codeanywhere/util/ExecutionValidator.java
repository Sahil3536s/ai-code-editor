package com.codeanywhere.util;

import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.dto.ExecutionRequest;
import com.codeanywhere.exception.ExecutionValidationException;
import com.codeanywhere.model.LanguageConfig;
import com.codeanywhere.service.LanguageService;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class ExecutionValidator {

    private final LanguageService languageService;
    private final ExecutionProperties executionProperties;

    public ExecutionValidator(LanguageService languageService, ExecutionProperties executionProperties) {
        this.languageService = languageService;
        this.executionProperties = executionProperties;
    }

    public LanguageConfig validate(ExecutionRequest request) {
        if (request == null) {
            throw new ExecutionValidationException("INVALID_REQUEST", "Request body is required.");
        }

        if (request.code() == null || request.code().isEmpty()) {
            throw new ExecutionValidationException("INVALID_REQUEST", "Missing or invalid `code` field.");
        }

        if (request.language() == null || request.language().isBlank()) {
            throw new ExecutionValidationException("INVALID_REQUEST", "Missing or invalid `language` field.");
        }

        String stdinData = request.safeInput();
        int inputBytes = stdinData.getBytes(StandardCharsets.UTF_8).length;
        if (inputBytes > executionProperties.getMaxInputBytes()) {
            throw new ExecutionValidationException(
                    "INVALID_REQUEST",
                    String.format("stdin input too large: %d bytes (limit: %d bytes).",
                            inputBytes, executionProperties.getMaxInputBytes())
            );
        }

        String langKey = request.language().trim().toLowerCase();
        LanguageConfig langConfig = languageService.findById(langKey)
                .orElseThrow(() -> new ExecutionValidationException(
                        "UNSUPPORTED_LANGUAGE",
                        String.format("Unsupported language: \"%s\". Supported: %s.",
                                request.language(),
                                String.join(", ", languageService.getSupportedLanguageKeys()))
                ));

        if (langConfig.isWeb()) {
            throw new ExecutionValidationException(
                    "WEB_LANGUAGE",
                    String.format("\"%s\" is browser-rendered and cannot be executed server-side.", langKey)
            );
        }

        int codeBytes = request.code().getBytes(StandardCharsets.UTF_8).length;
        if (codeBytes > executionProperties.getMaxCodeBytes()) {
            throw new ExecutionValidationException(
                    "INVALID_REQUEST",
                    String.format("Code too large: %d bytes (limit: %d bytes).",
                            codeBytes, executionProperties.getMaxCodeBytes())
            );
        }

        return langConfig;
    }
}

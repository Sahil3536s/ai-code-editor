package com.codeanywhere.util;

import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.dto.ExecutionRequest;
import com.codeanywhere.exception.ExecutionValidationException;
import com.codeanywhere.model.LanguageConfig;
import com.codeanywhere.service.LanguageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExecutionValidatorTest {

    private ExecutionValidator validator;

    @BeforeEach
    void setUp() {
        ExecutionProperties props = new ExecutionProperties();
        props.setMaxCodeBytes(1024);
        props.setMaxInputBytes(256);
        validator = new ExecutionValidator(new LanguageService(), props);
    }

    @Test
    void validatesSupportedLanguages() {
        for (String lang : new String[]{"python", "java", "c", "cpp", "javascript", "typescript", "go", "rust", "ruby", "php"}) {
            LanguageConfig cfg = validator.validate(new ExecutionRequest("code", lang, ""));
            assertThat(cfg.id()).isEqualTo(lang);
        }
    }

    @Test
    void rejectsEmptyCode() {
        assertThatThrownBy(() -> validator.validate(new ExecutionRequest("", "python", "")))
                .isInstanceOf(ExecutionValidationException.class)
                .hasFieldOrPropertyWithValue("errorType", "INVALID_REQUEST");
    }

    @Test
    void rejectsInvalidLanguage() {
        assertThatThrownBy(() -> validator.validate(new ExecutionRequest("print(1)", "brainfuck", "")))
                .isInstanceOf(ExecutionValidationException.class)
                .hasFieldOrPropertyWithValue("errorType", "UNSUPPORTED_LANGUAGE");
    }

    @Test
    void rejectsWebLanguage() {
        assertThatThrownBy(() -> validator.validate(new ExecutionRequest("<div/>", "react", "")))
                .isInstanceOf(ExecutionValidationException.class)
                .hasFieldOrPropertyWithValue("errorType", "WEB_LANGUAGE");
    }

    @Test
    void rejectsOversizedCode() {
        String hugeCode = "a".repeat(2048);
        assertThatThrownBy(() -> validator.validate(new ExecutionRequest(hugeCode, "python", "")))
                .isInstanceOf(ExecutionValidationException.class)
                .hasFieldOrPropertyWithValue("errorType", "INVALID_REQUEST");
    }

    @Test
    void rejectsOversizedStdin() {
        String hugeInput = "x".repeat(512);
        assertThatThrownBy(() -> validator.validate(new ExecutionRequest("print(1)", "python", hugeInput)))
                .isInstanceOf(ExecutionValidationException.class)
                .hasFieldOrPropertyWithValue("errorType", "INVALID_REQUEST");
    }
}

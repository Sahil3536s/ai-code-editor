package com.codeanywhere.service;

import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.dto.ExecutionRequest;
import com.codeanywhere.dto.LanguageInfo;
import com.codeanywhere.exception.ExecutionValidationException;
import com.codeanywhere.model.LanguageConfig;
import com.codeanywhere.util.ExecutionValidator;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LanguageServiceTest {

    private final LanguageService languageService = new LanguageService();

    @Test
    void definesPinnedDockerImagesAndExplicitVersionsForAllBackendRuntimes() {
        List<LanguageInfo> languages = languageService.getSupportedLanguages();
        assertThat(languages)
                .extracting(LanguageInfo::key)
                .containsExactly("python", "javascript", "typescript", "java", "cpp", "c", "go", "rust", "ruby", "php");

        for (LanguageInfo info : languages) {
            assertThat(info.version()).isNotBlank();
            LanguageConfig cfg = languageService.findById(info.key()).orElseThrow();
            assertThat(cfg.isWeb()).isFalse();
            assertThat(cfg.dockerImage()).isNotBlank().contains(":");
            assertThat(cfg.dockerImage()).doesNotEndWith(":latest").doesNotEndWith(":alpine").doesNotEndWith(":slim");
            assertThat(cfg.pistonLanguage()).isNotBlank();
            assertThat(cfg.pistonVersion()).isNotBlank();
            assertThat(cfg.runCommand()).isNotEmpty();
        }
    }

    @Test
    void typeScriptCompilesAndTypeChecksBeforeExecution() {
        LanguageConfig ts = languageService.findById("typescript").orElseThrow();
        String joined = String.join(" ", ts.runCommand());
        assertThat(ts.dockerImage()).isEqualTo("denoland/deno:2.1.4");
        assertThat(joined).contains("NO_COLOR=1");
        assertThat(joined).contains("deno check --no-lock /code/main.ts");
        assertThat(joined).contains("deno run --no-remote --allow-read=/code /code/main.ts");
        assertThat(joined).contains("Compilation error:");
    }

    @Test
    void goUsesPreCachedRuntimeAndCompileAndRunFlow() {
        LanguageConfig go = languageService.findById("go").orElseThrow();
        String joined = String.join(" ", go.runCommand());
        assertThat(go.dockerImage()).isEqualTo("golang:1.19-alpine");
        assertThat(joined).contains("GOMAXPROCS=1");
        assertThat(joined).contains("go build -p 1 -o /tmp/prog /code/main.go");
        assertThat(joined).contains("Compilation error:");
    }

    @Test
    void reactIsMarkedBrowserOnlyAndRejectedFromServerExecution() {
        LanguageConfig react = languageService.findById("react").orElseThrow();
        assertThat(react.isWeb()).isTrue();
        assertThat(react.dockerImage()).isNull();
        assertThat(languageService.getSupportedLanguageKeys()).doesNotContain("react");

        ExecutionValidator validator = new ExecutionValidator(languageService, new ExecutionProperties());
        assertThatThrownBy(() -> validator.validate(new ExecutionRequest("export default function App(){}", "react", "")))
                .isInstanceOf(ExecutionValidationException.class)
                .hasFieldOrPropertyWithValue("errorType", "WEB_LANGUAGE");
    }
}

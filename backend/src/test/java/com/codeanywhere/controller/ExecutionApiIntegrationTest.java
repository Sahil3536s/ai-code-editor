package com.codeanywhere.controller;

import com.codeanywhere.dto.AiRequest;
import com.codeanywhere.dto.AiResponse;
import com.codeanywhere.exception.AiServiceException;
import com.codeanywhere.exception.DockerUnavailableException;
import com.codeanywhere.exception.PistonUnavailableException;
import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.model.LanguageConfig;
import com.codeanywhere.service.DockerExecutionService;
import com.codeanywhere.service.GeminiService;
import com.codeanywhere.service.PistonExecutionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.execution.max-code-bytes=200",
        "app.execution.max-input-bytes=64",
        "app.rate-limit.enabled=false",
        "app.cors.allowed-origins=http://localhost:5173"
})
class ExecutionApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DockerExecutionService dockerExecutionService;

    @MockBean
    private PistonExecutionService pistonExecutionService;

    @MockBean
    private GeminiService geminiService;

    @Test
    void healthAndLanguagesEndpointsReturnExpectedContract() throws Exception {
        when(dockerExecutionService.isAvailable()).thenReturn(true);

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.backend").value("spring-boot"))
                .andExpect(jsonPath("$.engine").value("docker"))
                .andExpect(jsonPath("$.supportedLanguages").isArray())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"));

        mockMvc.perform(get("/api/languages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.languages[0].key").value("python"))
                .andExpect(jsonPath("$.languages.length()").value(10));

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists());
    }

    @Test
    void executesPythonJavaCCppJavascriptAndStdin() throws Exception {
        for (String lang : new String[]{"python", "java", "c", "cpp", "javascript"}) {
            when(dockerExecutionService.execute(
                    argThat((LanguageConfig cfg) -> cfg != null && cfg.id().equals(lang)),
                    anyString(),
                    eq("test-stdin"),
                    anyString()
            )).thenReturn(new ExecutionResult(
                    "exec-" + lang, lang, 0, "ok-" + lang + "\n", "", false, 45L, "docker"
            ));

            mockMvc.perform(post("/api/execute")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"language":"%s","code":"print(1)","input":"test-stdin"}
                                    """.formatted(lang)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.language").value(lang))
                    .andExpect(jsonPath("$.engine").value("docker"))
                    .andExpect(jsonPath("$.exitCode").value(0))
                    .andExpect(jsonPath("$.stdout").value("ok-" + lang + "\n"))
                    .andExpect(jsonPath("$.output").value("ok-" + lang + "\n"))
                    .andExpect(jsonPath("$.timedOut").value(false));
        }
    }

    @Test
    void rejectsInvalidLanguageEmptyCodeOversizedCodeAndWebLanguage() throws Exception {
        mockMvc.perform(post("/api/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"unknownlang","code":"print(1)","input":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorType").value("UNSUPPORTED_LANGUAGE"));

        mockMvc.perform(post("/api/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"python","code":"","input":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorType").value("INVALID_REQUEST"));

        mockMvc.perform(post("/api/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"react","code":"export default function App(){}","input":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorType").value("WEB_LANGUAGE"));

        String oversized = "x".repeat(300);
        mockMvc.perform(post("/api/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"python","code":"%s","input":""}
                                """.formatted(oversized)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorType").value("INVALID_REQUEST"));
    }

    @Test
    void returnsCompilationRuntimeMemoryAndTimeoutErrorsWithoutFallingBack() throws Exception {
        // Compilation error
        when(dockerExecutionService.execute(any(), eq("bad java"), anyString(), anyString()))
                .thenReturn(new ExecutionResult(
                        "exec-comp", "java", 1,
                        "Compilation error:\nMain.java:1: error: reached end of file", "",
                        false, 100L, "docker"
                ));

        mockMvc.perform(post("/api/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"java","code":"bad java","input":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorType").value("COMPILATION_ERROR"))
                .andExpect(jsonPath("$.engine").value("docker"));

        // Runtime error
        when(dockerExecutionService.execute(any(), eq("1/0"), anyString(), anyString()))
                .thenReturn(new ExecutionResult(
                        "exec-rt", "python", 1, "", "ZeroDivisionError: division by zero",
                        false, 60L, "docker"
                ));

        mockMvc.perform(post("/api/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"python","code":"1/0","input":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorType").value("RUNTIME_ERROR"));

        // Memory limit OOM (exit 137)
        when(dockerExecutionService.execute(any(), eq("oom"), anyString(), anyString()))
                .thenReturn(new ExecutionResult(
                        "exec-oom", "python", 137, "", "Killed", false, 80L, "docker"
                ));

        mockMvc.perform(post("/api/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"python","code":"oom","input":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.exitCode").value(137))
                .andExpect(jsonPath("$.errorType").value("RUNTIME_ERROR"));

        // Timeout
        when(dockerExecutionService.execute(any(), eq("while True: pass"), anyString(), anyString()))
                .thenReturn(new ExecutionResult(
                        "exec-to", "python", 124, "", "Execution timed out", true, 10000L, "docker"
                ));

        mockMvc.perform(post("/api/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"python","code":"while True: pass","input":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.timedOut").value(true))
                .andExpect(jsonPath("$.errorType").value("TIMEOUT"));

        verifyNoInteractions(pistonExecutionService);
    }

    @Test
    void fallsBackToPistonAndHandlesPistonFailure() throws Exception {
        when(dockerExecutionService.execute(any(), eq("print('piston')"), anyString(), anyString()))
                .thenThrow(new DockerUnavailableException("Docker unavailable"));
        when(pistonExecutionService.execute(any(), eq("print('piston')"), anyString(), anyString()))
                .thenReturn(new ExecutionResult("exec-p", "python", 0, "piston\n", "", false, 150L, "piston"));

        mockMvc.perform(post("/api/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"python","code":"print('piston')","input":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.engine").value("piston"))
                .andExpect(jsonPath("$.stdout").value("piston\n"));

        when(dockerExecutionService.execute(any(), eq("print('fail')"), anyString(), anyString()))
                .thenThrow(new DockerUnavailableException("Docker unavailable"));
        when(pistonExecutionService.execute(any(), eq("print('fail')"), anyString(), anyString()))
                .thenThrow(new PistonUnavailableException("Piston API unreachable"));

        mockMvc.perform(post("/api/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"python","code":"print('fail')","input":""}
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.dockerUnavailable").value(true));
    }

    @Test
    void aiEndpointsWorkAndHandleGeminiFailure() throws Exception {
        when(geminiService.chat(any(AiRequest.class)))
                .thenReturn(AiResponse.ok("chat", "Hello from Gemini", "gemini-3.5-flash-lite"));
        when(geminiService.explain(any(AiRequest.class)))
                .thenReturn(AiResponse.ok("explain", "Explained", "gemini-3.5-flash-lite"));
        when(geminiService.optimize(any(AiRequest.class)))
                .thenReturn(AiResponse.ok("optimize", "Optimized", "gemini-3.5-flash-lite"));
        when(geminiService.generateTests(any(AiRequest.class)))
                .thenReturn(AiResponse.ok("generate-tests", "Tests", "gemini-3.5-flash-lite"));
        when(geminiService.debug(any(AiRequest.class)))
                .thenThrow(new AiServiceException(HttpStatus.BAD_GATEWAY, "AI_UNAVAILABLE", "Gemini unavailable"));

        mockMvc.perform(post("/api/ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"print(1)","language":"python","prompt":"Explain"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.response").value("Hello from Gemini"));

        mockMvc.perform(post("/api/ai/explain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"print(1)","language":"python"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("explain"));

        mockMvc.perform(post("/api/ai/optimize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"print(1)","language":"python"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("optimize"));

        mockMvc.perform(post("/api/ai/generate-tests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"print(1)","language":"python"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("generate-tests"));

        mockMvc.perform(post("/api/ai/debug")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"print(1)","language":"python"}
                                """))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("Gemini unavailable"));
    }

    @Test
    void enforcesCorsRestrictions() throws Exception {
        when(dockerExecutionService.isAvailable()).thenReturn(true);

        mockMvc.perform(options("/api/execute")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));

        mockMvc.perform(options("/api/execute")
                        .header(HttpHeaders.ORIGIN, "https://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}

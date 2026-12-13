package com.codeanywhere.controller;

import com.codeanywhere.dto.AiRequest;
import com.codeanywhere.dto.AiResponse;
import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.service.DockerExecutionService;
import com.codeanywhere.service.GeminiService;
import com.codeanywhere.service.PistonExecutionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.rate-limit.enabled=false",
        "app.security.require-auth-for-execute=true",
        "app.security.require-auth-for-ai=true"
})
class AuthExecuteEnabledIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private DockerExecutionService dockerExecutionService;

    @MockBean
    private PistonExecutionService pistonExecutionService;

    @MockBean
    private GeminiService geminiService;

    @Test
    void requiresJwtForExecuteAndAiWhenConfigured() throws Exception {
        mockMvc.perform(post("/api/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"python","code":"print(1)","input":""}
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"python","code":"print(1)","prompt":"hi"}
                                """))
                .andExpect(status().isUnauthorized());

        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"auth_exec_user","email":"authexec@example.com","password":"StrongPass123!"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String token = objectMapper.readTree(reg.getResponse().getContentAsString()).get("token").asText();

        when(dockerExecutionService.execute(any(), anyString(), anyString(), anyString()))
                .thenReturn(new ExecutionResult("e1", "python", 0, "1\n", "", false, 20L, "docker"));
        when(geminiService.chat(any(AiRequest.class)))
                .thenReturn(AiResponse.ok("chat", "hi", "gemini-3.5-flash-lite"));

        mockMvc.perform(post("/api/execute")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"python","code":"print(1)","input":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/ai/chat")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"language":"python","code":"print(1)","prompt":"hi"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}

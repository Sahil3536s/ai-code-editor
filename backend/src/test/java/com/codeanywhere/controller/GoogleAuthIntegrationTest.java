package com.codeanywhere.controller;

import com.codeanywhere.repository.UserRepository;
import com.codeanywhere.security.GoogleTokenVerifier;
import com.codeanywhere.service.DockerExecutionService;
import com.codeanywhere.service.GeminiService;
import com.codeanywhere.service.PistonExecutionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Nested;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GoogleAuthIntegrationTest {

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @TestPropertySource(properties = {
            "app.rate-limit.enabled=false",
            "app.google.client-id="
    })
    class WhenUnconfigured {
        @Autowired
        private MockMvc mockMvc;

        @MockBean
        private DockerExecutionService dockerExecutionService;

        @MockBean
        private PistonExecutionService pistonExecutionService;

        @MockBean
        private GeminiService geminiService;

        @Test
        void reportsDisabledProviderAndReturns503OnGoogleLogin() throws Exception {
            mockMvc.perform(get("/api/auth/providers"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.google.enabled").value(false));

            mockMvc.perform(post("/api/auth/google")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"idToken\":\"fake-google-token\"}"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.errorType").value("GOOGLE_AUTH_UNAVAILABLE"));
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @TestPropertySource(properties = {
            "app.rate-limit.enabled=false",
            "app.google.client-id=test-google-client.apps.googleusercontent.com"
    })
    class WhenConfigured {
        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private ObjectMapper objectMapper;

        @Autowired
        private UserRepository userRepository;

        @MockBean
        private GoogleTokenVerifier googleTokenVerifier;

        @MockBean
        private DockerExecutionService dockerExecutionService;

        @MockBean
        private PistonExecutionService pistonExecutionService;

        @MockBean
        private GeminiService geminiService;

        @Test
        void exposesProviderConfigCreatesReusesAndLinksUsersSafely() throws Exception {
            mockMvc.perform(get("/api/auth/providers"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.google.enabled").value(true))
                    .andExpect(jsonPath("$.google.clientId").value("test-google-client.apps.googleusercontent.com"));

            mockMvc.perform(post("/api/auth/google")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"idToken\":\"\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorType").value("INVALID_REQUEST"));

            when(googleTokenVerifier.verify("valid-google-token-1"))
                    .thenReturn(new GoogleTokenVerifier.GoogleUserClaims("sub-google-1", "google.new@example.com", true, "Google Dev"));

            MvcResult firstLogin = mockMvc.perform(post("/api/auth/google")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"idToken\":\"valid-google-token-1\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.token").isNotEmpty())
                    .andExpect(jsonPath("$.user.email").value("google.new@example.com"))
                    .andReturn();

            JsonNode firstJson = objectMapper.readTree(firstLogin.getResponse().getContentAsString());
            String firstJwt = firstJson.get("token").asText();
            String firstUserId = firstJson.get("user").get("id").asText();

            // JWT works for authenticated endpoints
            mockMvc.perform(get("/api/auth/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + firstJwt))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(firstUserId));

            // Subsequent Google login with same sub returns the same user without duplicating
            MvcResult secondLogin = mockMvc.perform(post("/api/auth/google")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"idToken\":\"valid-google-token-1\"}"))
                    .andExpect(status().isOk())
                    .andReturn();
            assertThat(objectMapper.readTree(secondLogin.getResponse().getContentAsString()).get("user").get("id").asText())
                    .isEqualTo(firstUserId);

            // Google-only user cannot authenticate via blank/any password login (no NPE)
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"identifier\":\"google.new@example.com\",\"password\":\"AnyPassword123\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errorType").value("UNAUTHORIZED"));

            // Existing local user with matching verified email gets linked to Google sub cleanly
            MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"local_bob\",\"email\":\"bob.local@example.com\",\"password\":\"LocalPass123!\"}"))
                    .andExpect(status().isCreated())
                    .andReturn();
            String localUserId = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("user").get("id").asText();

            when(googleTokenVerifier.verify("valid-google-token-bob"))
                    .thenReturn(new GoogleTokenVerifier.GoogleUserClaims("sub-bob-99", "bob.local@example.com", true, "Local Bob"));

            MvcResult linkedLogin = mockMvc.perform(post("/api/auth/google")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"idToken\":\"valid-google-token-bob\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.user.id").value(localUserId))
                    .andReturn();
            assertThat(objectMapper.readTree(linkedLogin.getResponse().getContentAsString()).get("user").get("username").asText())
                    .isEqualTo("local_bob");

            var linkedEntity = userRepository.findByEmailIgnoreCase("bob.local@example.com").orElseThrow();
            assertThat(linkedEntity.getAuthProvider()).isEqualTo("LOCAL,GOOGLE");
            assertThat(linkedEntity.getGoogleSub()).isEqualTo("sub-bob-99");
        }
    }
}

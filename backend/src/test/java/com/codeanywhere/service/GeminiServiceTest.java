package com.codeanywhere.service;

import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.config.GeminiConfig;
import com.codeanywhere.dto.AiRequest;
import com.codeanywhere.dto.AiResponse;
import com.codeanywhere.exception.AiServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiServiceTest {

    private MockRestServiceServer server;
    private GeminiConfig geminiConfig;
    private GeminiService geminiService;

    @BeforeEach
    void setUp() {
        geminiConfig = new GeminiConfig();
        geminiConfig.setApiKey("test-secret-key");
        geminiConfig.setModel("gemini-3.5-flash-lite");
        geminiConfig.setBaseUrl("https://generativelanguage.googleapis.com/v1beta");
        geminiConfig.setMaxPromptBytes(4096);

        RestClient.Builder builder = RestClient.builder().baseUrl(geminiConfig.getBaseUrl());
        server = MockRestServiceServer.bindTo(builder).build();

        ExecutionProperties execProps = new ExecutionProperties();
        execProps.setMaxCodeBytes(10240);

        geminiService = new GeminiService(builder.build(), geminiConfig, execProps);
    }

    @Test
    void callsGeminiWithHeaderAuthAndReturnsParsedText() {
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-secret-key"))
                .andRespond(withSuccess("""
                        {
                          "candidates": [
                            { "content": { "parts": [ { "text": "This prints Hello." } ] } }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        AiResponse response = geminiService.explain(new AiRequest("print('Hello')", "python", null, null));

        assertThat(response.success()).isTrue();
        assertThat(response.action()).isEqualTo("explain");
        assertThat(response.response()).isEqualTo("This prints Hello.");
        assertThat(response.model()).isEqualTo("gemini-3.5-flash-lite");
        server.verify();
    }

    @Test
    void handlesGeminiRateLimitError() {
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> geminiService.chat(new AiRequest("print(1)", "python", "Explain?", null)))
                .isInstanceOf(AiServiceException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.TOO_MANY_REQUESTS)
                .hasFieldOrPropertyWithValue("errorType", "AI_RATE_LIMITED");
    }

    @Test
    void handlesGeminiServerError() {
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> geminiService.debug(new AiRequest("x = 1/0", "python", null, "ZeroDivisionError")))
                .isInstanceOf(AiServiceException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_GATEWAY);
    }

    @Test
    void failsCleanlyWhenApiKeyNotConfigured() {
        geminiConfig.setApiKey("");
        assertThatThrownBy(() -> geminiService.optimize(new AiRequest("print(1)", "python", null, null)))
                .isInstanceOf(AiServiceException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.SERVICE_UNAVAILABLE)
                .hasFieldOrPropertyWithValue("errorType", "AI_NOT_CONFIGURED");
    }

    @Test
    void handlesUpstreamTimeoutAndTruncatesOversizedResponse() {
        geminiConfig.setMaxResponseBytes(256);
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"))
                .andRespond(request -> {
                    throw new ResourceAccessException("Read timed out", new SocketTimeoutException("Read timed out"));
                });

        assertThatThrownBy(() -> geminiService.chat(new AiRequest("print(1)", "python", "Hi", null)))
                .isInstanceOf(AiServiceException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.GATEWAY_TIMEOUT)
                .hasFieldOrPropertyWithValue("errorType", "AI_TIMEOUT");

        String longText = "A".repeat(400);
        String truncated = geminiService.truncateResponse(longText);
        assertThat(truncated).contains("[AI response truncated");
        assertThat(truncated.length()).isLessThan(longText.length());
    }

    @Test
    void handlesRestClientWrappedTimeoutAsGatewayTimeout() {
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"))
                .andRespond(request -> {
                    throw new RestClientException("Stream read failed", new SocketTimeoutException("Read timed out"));
                });

        assertThatThrownBy(() -> geminiService.chat(new AiRequest("print(1)", "python", "Hi", null)))
                .isInstanceOf(AiServiceException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.GATEWAY_TIMEOUT)
                .hasFieldOrPropertyWithValue("errorType", "AI_TIMEOUT");
    }
}

package com.codeanywhere.service;

import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.exception.DockerUnavailableException;
import com.codeanywhere.exception.ExecutionValidationException;
import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.model.LanguageConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class RemoteExecutionWorkerClientTest {

    private final LanguageService languageService = new LanguageService();
    private MockRestServiceServer server;
    private RemoteExecutionWorkerClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();

        ExecutionProperties props = new ExecutionProperties();
        props.setWorkerUrl("http://execution-worker:3002");
        props.setWorkerToken("worker-secret-token");
        props.setTimeoutMs(5000L);

        client = new RemoteExecutionWorkerClient(props, builder.build(), new ObjectMapper());
    }

    @Test
    void executesRemoteWorkerWithAuthHeader() {
        server.expect(requestTo("http://execution-worker:3002/internal/execute"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Worker-Token", "worker-secret-token"))
                .andRespond(withSuccess("""
                        {
                          "executionId": "exec-w1",
                          "language": "java",
                          "exitCode": 0,
                          "stdout": "Hello Java\\n",
                          "stderr": "",
                          "timedOut": false,
                          "durationMs": 120,
                          "engine": "docker",
                          "success": true
                        }
                        """, MediaType.APPLICATION_JSON));

        LanguageConfig java = languageService.findById("java").orElseThrow();
        ExecutionResult result = client.execute(java, "class Main {}", "", "exec-w1");

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.stdout()).isEqualTo("Hello Java\n");
        assertThat(result.engine()).isEqualTo("docker");
        server.verify();
    }

    @Test
    void propagatesValidationErrorWithoutFallingBackToPiston() {
        server.expect(requestTo("http://execution-worker:3002/internal/execute"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"errorType":"INVALID_REQUEST","error":"Code too large"}
                                """));

        LanguageConfig java = languageService.findById("java").orElseThrow();
        assertThatThrownBy(() -> client.execute(java, "x", "", "exec-w2"))
                .isInstanceOf(ExecutionValidationException.class)
                .hasMessageContaining("Code too large");
    }

    @Test
    void rejectsUnauthorizedWorkerTokenWithoutFallingBackToPiston() {
        server.expect(requestTo("http://execution-worker:3002/internal/execute"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        LanguageConfig java = languageService.findById("java").orElseThrow();
        assertThatThrownBy(() -> client.execute(java, "x", "", "exec-w3"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("401");
    }

    @Test
    void throwsDockerUnavailableWhenWorkerReturns503() {
        server.expect(requestTo("http://execution-worker:3002/internal/execute"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"errorType":"DOCKER_UNAVAILABLE","error":"Daemon paused","dockerUnavailable":true}
                                """));

        LanguageConfig java = languageService.findById("java").orElseThrow();
        assertThatThrownBy(() -> client.execute(java, "x", "", "exec-w4"))
                .isInstanceOf(DockerUnavailableException.class)
                .hasMessageContaining("Daemon paused");
    }
}

package com.codeanywhere.service;

import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.config.PistonProperties;
import com.codeanywhere.exception.PistonUnavailableException;
import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.model.LanguageConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PistonExecutionServiceTest {

    private final LanguageService languageService = new LanguageService();
    private MockRestServiceServer server;
    private PistonExecutionService pistonService;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        PistonProperties pistonProps = new PistonProperties();
        pistonProps.setApiUrl("https://emkc.org/api/v2/piston/execute");
        ExecutionProperties execProps = new ExecutionProperties();
        execProps.setMaxOutputBytes(65536);

        pistonService = new PistonExecutionService(builder.build(), pistonProps, execProps);
    }

    @Test
    void executesPythonViaPistonSuccessfully() {
        server.expect(requestTo("https://emkc.org/api/v2/piston/execute"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {
                          "language": "python",
                          "version": "3.10.0",
                          "run": {
                            "stdout": "Hello World\\n",
                            "stderr": "",
                            "output": "Hello World\\n",
                            "code": 0,
                            "signal": null
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        LanguageConfig python = languageService.findById("python").orElseThrow();
        ExecutionResult result = pistonService.execute(python, "print('Hello World')", "", "exec-1");

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.stdout()).isEqualTo("Hello World\n");
        assertThat(result.engine()).isEqualTo("piston");
        server.verify();
    }

    @Test
    void handlesPistonCompilationErrorStage() {
        server.expect(requestTo("https://emkc.org/api/v2/piston/execute"))
                .andRespond(withSuccess("""
                        {
                          "language": "c++",
                          "version": "10.2.0",
                          "compile": {
                            "stdout": "",
                            "stderr": "main.cpp:1:1: error: expected unqualified-id",
                            "code": 1
                          },
                          "run": { "stdout": "", "stderr": "", "code": 0 }
                        }
                        """, MediaType.APPLICATION_JSON));

        LanguageConfig cpp = languageService.findById("cpp").orElseThrow();
        ExecutionResult result = pistonService.execute(cpp, "bad code", "", "exec-2");

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.stdout()).startsWith("Compilation error:\n");
        assertThat(result.engine()).isEqualTo("piston");
    }

    @Test
    void throwsPistonUnavailableOnUpstreamError() {
        server.expect(requestTo("https://emkc.org/api/v2/piston/execute"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        LanguageConfig python = languageService.findById("python").orElseThrow();
        assertThatThrownBy(() -> pistonService.execute(python, "print(1)", "", "exec-3"))
                .isInstanceOf(PistonUnavailableException.class);
    }
}

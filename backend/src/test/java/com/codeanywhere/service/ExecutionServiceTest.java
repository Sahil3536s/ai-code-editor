package com.codeanywhere.service;

import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.dto.ExecutionRequest;
import com.codeanywhere.dto.ExecutionResponse;
import com.codeanywhere.exception.DockerUnavailableException;
import com.codeanywhere.exception.ExecutionQueueFullException;
import com.codeanywhere.exception.ExecutionTimeoutException;
import com.codeanywhere.exception.PistonUnavailableException;
import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.util.ExecutionValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExecutionServiceTest {

    private final LanguageService languageService = new LanguageService();

    @Mock
    private DockerExecutionService dockerExecutionService;

    @Mock
    private PistonExecutionService pistonExecutionService;

    private ExecutionService createService(int maxConcurrent, int maxQueueSize) {
        ExecutionProperties props = new ExecutionProperties();
        props.setMaxConcurrent(maxConcurrent);
        props.setMaxQueueSize(maxQueueSize);
        props.setTimeoutMs(5000L);
        props.setMaxQueueWaitMs(5000L);
        props.setPistonFallbackEnabled(true);
        return new ExecutionService(
                new ExecutionValidator(languageService, props),
                dockerExecutionService,
                pistonExecutionService,
                props
        );
    }

    @Test
    void enforcesMaxQueueWaitTimeWhenWorkerIsDelayed() throws Exception {
        ExecutionProperties props = new ExecutionProperties();
        props.setMaxConcurrent(1);
        props.setMaxQueueSize(2);
        props.setTimeoutMs(5000L);
        props.setMaxQueueWaitMs(80L);

        ExecutionService service = new ExecutionService(
                new ExecutionValidator(languageService, props),
                dockerExecutionService,
                pistonExecutionService,
                props
        );

        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        when(dockerExecutionService.execute(any(), anyString(), anyString(), anyString()))
                .thenAnswer(inv -> {
                    entered.countDown();
                    release.await(5, TimeUnit.SECONDS);
                    return new ExecutionResult("id", "python", 0, "ok", "", false, 10L, "docker");
                });

        ExecutorService callers = Executors.newFixedThreadPool(2);
        try {
            Future<ExecutionResponse> first = callers.submit(() ->
                    service.execute(new ExecutionRequest("print(1)", "python", "")));
            assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();

            Future<ExecutionResponse> queued = callers.submit(() ->
                    service.execute(new ExecutionRequest("print(2)", "python", "")));

            Thread.sleep(150);
            release.countDown();

            assertThat(first.get(3, TimeUnit.SECONDS).success()).isTrue();
            assertThatThrownBy(() -> queued.get(3, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(ExecutionTimeoutException.class);
        } finally {
            release.countDown();
            callers.shutdownNow();
            service.shutdown();
        }
    }

    @Test
    void doesNotFallbackOnCompilationOrRuntimeError() {
        ExecutionService service = createService(2, 5);
        when(dockerExecutionService.execute(any(), anyString(), anyString(), anyString()))
                .thenReturn(new ExecutionResult(
                        "id-1", "java", 1,
                        "Compilation error:\nMain.java:1: error: ';' expected", "",
                        false, 120L, "docker"
                ));

        ExecutionResponse response = service.execute(new ExecutionRequest("class Main {}", "java", ""));

        assertThat(response.success()).isFalse();
        assertThat(response.errorType()).isEqualTo("COMPILATION_ERROR");
        assertThat(response.engine()).isEqualTo("docker");
        verifyNoInteractions(pistonExecutionService);
    }

    @Test
    void fallsBackToPistonWhenDockerUnavailable() {
        ExecutionService service = createService(2, 5);
        when(dockerExecutionService.execute(any(), anyString(), anyString(), anyString()))
                .thenThrow(new DockerUnavailableException("Docker daemon offline"));
        when(pistonExecutionService.execute(any(), anyString(), anyString(), anyString()))
                .thenReturn(new ExecutionResult(
                        "id-2", "python", 0, "Hello from Piston\n", "", false, 200L, "piston"
                ));

        ExecutionResponse response = service.execute(new ExecutionRequest("print('hi')", "python", ""));

        assertThat(response.success()).isTrue();
        assertThat(response.engine()).isEqualTo("piston");
        assertThat(response.stdout()).isEqualTo("Hello from Piston\n");
    }

    @Test
    void propagatesPistonFailureWhenBothDockerAndPistonFail() {
        ExecutionService service = createService(2, 5);
        when(dockerExecutionService.execute(any(), anyString(), anyString(), anyString()))
                .thenThrow(new DockerUnavailableException("Docker offline"));
        when(pistonExecutionService.execute(any(), anyString(), anyString(), anyString()))
                .thenThrow(new PistonUnavailableException("Piston API unreachable"));

        assertThatThrownBy(() -> service.execute(new ExecutionRequest("print(1)", "python", "")))
                .isInstanceOf(PistonUnavailableException.class);
    }

    @Test
    void rejectsRequestsWhenConcurrencyQueueIsFull() throws Exception {
        ExecutionService service = createService(1, 1);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        when(dockerExecutionService.execute(any(), anyString(), anyString(), anyString()))
                .thenAnswer(inv -> {
                    entered.countDown();
                    release.await(5, TimeUnit.SECONDS);
                    return new ExecutionResult("id", "python", 0, "ok", "", false, 10L, "docker");
                });

        ExecutorService callers = Executors.newFixedThreadPool(3);
        try {
            // 1st fills the single worker slot
            Future<ExecutionResponse> f1 = callers.submit(() ->
                    service.execute(new ExecutionRequest("print(1)", "python", "")));
            assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();

            // 2nd fills the single queue slot
            Future<ExecutionResponse> f2 = callers.submit(() ->
                    service.execute(new ExecutionRequest("print(2)", "python", "")));
            Thread.sleep(100);

            // 3rd must be rejected with ExecutionQueueFullException
            assertThatThrownBy(() -> service.execute(new ExecutionRequest("print(3)", "python", "")))
                    .isInstanceOf(ExecutionQueueFullException.class);

            release.countDown();
            assertThat(f1.get(3, TimeUnit.SECONDS).success()).isTrue();
            assertThat(f2.get(3, TimeUnit.SECONDS).success()).isTrue();
        } finally {
            release.countDown();
            callers.shutdownNow();
            service.shutdown();
        }
    }

    @Test
    void doesNotFallbackOnRuntimeErrorTimeoutOrWhenFallbackDisabled() {
        ExecutionService service = createService(2, 5);
        when(dockerExecutionService.execute(any(), anyString(), anyString(), anyString()))
                .thenReturn(new ExecutionResult("id-rt", "python", 1, "", "ZeroDivisionError", false, 50L, "docker"))
                .thenReturn(new ExecutionResult("id-to", "python", 124, "", "Execution timed out", true, 5000L, "docker"));

        ExecutionResponse runtimeErr = service.execute(new ExecutionRequest("print(1/0)", "python", ""));
        ExecutionResponse timeoutErr = service.execute(new ExecutionRequest("while True: pass", "python", ""));

        assertThat(runtimeErr.errorType()).isEqualTo("RUNTIME_ERROR");
        assertThat(timeoutErr.errorType()).isEqualTo("TIMEOUT");
        verifyNoInteractions(pistonExecutionService);

        ExecutionProperties disabledProps = new ExecutionProperties();
        disabledProps.setMaxConcurrent(1);
        disabledProps.setMaxQueueSize(1);
        disabledProps.setPistonFallbackEnabled(false);
        ExecutionService noFallbackService = new ExecutionService(
                new ExecutionValidator(languageService, disabledProps),
                dockerExecutionService,
                pistonExecutionService,
                disabledProps
        );
        when(dockerExecutionService.execute(any(), anyString(), anyString(), anyString()))
                .thenThrow(new DockerUnavailableException("Docker offline"));

        assertThatThrownBy(() -> noFallbackService.execute(new ExecutionRequest("print(1)", "python", "")))
                .isInstanceOf(DockerUnavailableException.class);
        verifyNoInteractions(pistonExecutionService);
        noFallbackService.shutdown();
        service.shutdown();
    }
}

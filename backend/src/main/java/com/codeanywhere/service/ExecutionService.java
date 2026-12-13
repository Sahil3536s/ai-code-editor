package com.codeanywhere.service;

import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.dto.ExecutionRequest;
import com.codeanywhere.dto.ExecutionResponse;
import com.codeanywhere.exception.DockerUnavailableException;
import com.codeanywhere.exception.ExecutionQueueFullException;
import com.codeanywhere.exception.ExecutionTimeoutException;
import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.model.LanguageConfig;
import com.codeanywhere.util.ExecutionValidator;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
@Service
public class ExecutionService {

    private static final String COMPILE_ERR_MARKER = "Compilation error:\n";

    private final ExecutionValidator validator;
    private final DockerExecutionService dockerExecutionService;
    private final RemoteExecutionWorkerClient remoteWorkerClient;
    private final PistonExecutionService pistonExecutionService;
    private final ExecutionProperties properties;
    private final ThreadPoolExecutor executor;
    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicInteger activeExecutions = new AtomicInteger(0);

    public ExecutionService(
            ExecutionValidator validator,
            DockerExecutionService dockerExecutionService,
            PistonExecutionService pistonExecutionService,
            ExecutionProperties properties
    ) {
        this(validator, dockerExecutionService, null, pistonExecutionService, properties);
    }

    @Autowired
    public ExecutionService(
            ExecutionValidator validator,
            DockerExecutionService dockerExecutionService,
            RemoteExecutionWorkerClient remoteWorkerClient,
            PistonExecutionService pistonExecutionService,
            ExecutionProperties properties
    ) {
        this.validator = validator;
        this.dockerExecutionService = dockerExecutionService;
        this.remoteWorkerClient = remoteWorkerClient;
        this.pistonExecutionService = pistonExecutionService;
        this.properties = properties;

        int maxConcurrent = Math.max(1, properties.getMaxConcurrent());
        int maxQueueSize = Math.max(1, properties.getMaxQueueSize());
        AtomicInteger threadCounter = new AtomicInteger(1);
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "exec-worker-" + threadCounter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };

        this.executor = new ThreadPoolExecutor(
                maxConcurrent,
                maxConcurrent,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(maxQueueSize),
                factory,
                new ThreadPoolExecutor.AbortPolicy()
        );
    }

    public ExecutionResponse execute(ExecutionRequest request) {
        totalRequests.incrementAndGet();
        LanguageConfig langConfig = validator.validate(request);

        String executionId = UUID.randomUUID().toString();
        String stdinData = request.safeInput();
        long enqueuedAtNanos = System.nanoTime();

        Future<ExecutionResult> future;
        try {
            future = executor.submit(() -> runWithFallback(
                    langConfig, request.code(), stdinData, executionId, enqueuedAtNanos
            ));
        } catch (RejectedExecutionException ex) {
            throw new ExecutionQueueFullException(
                    "Execution capacity exhausted. Please retry shortly."
            );
        }

        long maxTotalWaitMs = Math.max(1_000L, properties.getMaxQueueWaitMs())
                + Math.max(1_000L, properties.getTimeoutMs())
                + 5_000L;
        try {
            ExecutionResult result = future.get(maxTotalWaitMs, TimeUnit.MILLISECONDS);
            return formatResponse(result);
        } catch (InterruptedException ex) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new ExecutionTimeoutException("Execution was cancelled.", properties.getTimeoutMs());
        } catch (TimeoutException ex) {
            future.cancel(true);
            throw new ExecutionTimeoutException(
                    "Execution exceeded maximum wait limit.",
                    properties.getTimeoutMs()
            );
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtimeEx) {
                throw runtimeEx;
            }
            throw new IllegalStateException("Execution failed unexpectedly.", cause);
        }
    }

    private ExecutionResult runWithFallback(
            LanguageConfig langConfig,
            String code,
            String stdinData,
            String executionId,
            long enqueuedAtNanos
    ) {
        if (Thread.currentThread().isInterrupted()) {
            throw new ExecutionTimeoutException("Execution was cancelled before start.", properties.getTimeoutMs());
        }

        long waitedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - enqueuedAtNanos);
        long maxQueueWaitMs = properties.getMaxQueueWaitMs();
        if (maxQueueWaitMs > 0 && waitedMs > maxQueueWaitMs) {
            throw new ExecutionTimeoutException(
                    "Execution waited too long in queue (" + waitedMs + "ms > " + maxQueueWaitMs + "ms).",
                    maxQueueWaitMs
            );
        }

        ExecutionWorker worker = resolveWorker();
        activeExecutions.incrementAndGet();
        try {
            try {
                return worker.execute(langConfig, code, stdinData, executionId);
            } catch (DockerUnavailableException dockerEx) {
                if (!properties.isPistonFallbackEnabled()) {
                    throw dockerEx;
                }
                log.warn("[exec:{}] Docker unavailable ({}). Falling back to Piston.",
                        executionId.substring(0, 8), dockerEx.getMessage());
                return pistonExecutionService.execute(langConfig, code, stdinData, executionId);
            }
        } finally {
            activeExecutions.decrementAndGet();
        }
    }

    private ExecutionWorker resolveWorker() {
        if (remoteWorkerClient != null && remoteWorkerClient.isRemoteConfigured()) {
            return remoteWorkerClient;
        }
        return dockerExecutionService;
    }

    public boolean isWorkerDockerAvailable() {
        return resolveWorker().isAvailable();
    }

    public String getWorkerMode() {
        return (remoteWorkerClient != null && remoteWorkerClient.isRemoteConfigured()) ? "remote-worker" : "local-docker";
    }

    public ExecutionResponse formatResponse(ExecutionResult result) {
        boolean success = result.isSuccess();
        String error = null;
        String errorType = null;
        String output = result.stdout() == null ? "" : result.stdout();

        if (result.timedOut()) {
            error = String.format("Execution timed out after %.1fs.", properties.getTimeoutMs() / 1000.0);
            errorType = "TIMEOUT";
        } else if (result.exitCode() != 0) {
            int markerIdx = output.indexOf(COMPILE_ERR_MARKER);
            if (markerIdx != -1) {
                errorType = "COMPILATION_ERROR";
                error = output.substring(markerIdx).trim();
                output = output.substring(0, markerIdx).trim();
            } else {
                errorType = "RUNTIME_ERROR";
                String stderrTrimmed = result.stderr() == null ? "" : result.stderr().trim();
                error = !stderrTrimmed.isEmpty()
                        ? stderrTrimmed
                        : "Process exited with code " + result.exitCode() + ".";
            }
        }

        return new ExecutionResponse(
                result.executionId(),
                result.language(),
                result.exitCode(),
                result.stdout() == null ? "" : result.stdout(),
                result.stderr() == null ? "" : result.stderr(),
                result.timedOut(),
                result.durationMs(),
                result.engine(),
                success,
                output,
                error,
                errorType,
                result.durationMs(),
                null
        );
    }

    public int getRunningCount() {
        return activeExecutions.get();
    }

    public int getQueuedCount() {
        return executor.getQueue().size();
    }

    public long getTotalRequests() {
        return totalRequests.get();
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}

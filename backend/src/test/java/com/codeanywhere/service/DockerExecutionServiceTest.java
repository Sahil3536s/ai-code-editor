package com.codeanywhere.service;

import com.codeanywhere.config.DockerConfig;
import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.exception.DockerUnavailableException;
import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.model.LanguageConfig;
import com.codeanywhere.util.DockerCommandBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DockerExecutionServiceTest {

    @TempDir
    Path tempDir;

    private final LanguageService languageService = new LanguageService();

    @Test
    void executesAndCleansUpTempWorkspaceAndCapturesStdin() {
        DockerConfig dockerConfig = new DockerConfig();
        dockerConfig.setTempDir(tempDir.toString());
        ExecutionProperties execProps = new ExecutionProperties();
        execProps.setTimeoutMs(2000L);
        execProps.setMaxOutputBytes(1024);

        List<List<String>> quickCommands = new ArrayList<>();
        ByteArrayOutputStream capturedStdin = new ByteArrayOutputStream();

        DockerExecutionService service = new DockerExecutionService(
                dockerConfig, execProps, new DockerCommandBuilder(dockerConfig)
        ) {
            @Override
            protected QuickCommandResult runQuickCommand(List<String> command, long timeoutMs) {
                quickCommands.add(command);
                return new QuickCommandResult(0, "29.8.0", "");
            }

            @Override
            protected Process startProcess(List<String> command) {
                return new FakeProcess(0, "Hello Stdin\n", "", false, capturedStdin);
            }
        };

        LanguageConfig python = languageService.findById("python").orElseThrow();
        ExecutionResult result = service.execute(python, "print(input())", "Docker Stdin Test", "exec-id-1");

        assertThat(result.exitCode()).isZero();
        assertThat(result.stdout()).isEqualTo("Hello Stdin\n");
        assertThat(result.stderr()).isEmpty();
        assertThat(result.timedOut()).isFalse();
        assertThat(result.engine()).isEqualTo("docker");
        assertThat(capturedStdin.toString(StandardCharsets.UTF_8)).isEqualTo("Docker Stdin Test");
        // Workspace cleaned up
        assertThat(Files.exists(tempDir.resolve("codeanywhere-exec-id-1"))).isFalse();
        // docker rm -f called in cleanup
        assertThat(quickCommands.stream().anyMatch(c -> c.contains("rm") && c.contains("-f"))).isTrue();
    }

    @Test
    void killsContainerOnInfiniteLoopTimeout() {
        DockerConfig dockerConfig = new DockerConfig();
        dockerConfig.setTempDir(tempDir.toString());
        ExecutionProperties execProps = new ExecutionProperties();
        execProps.setTimeoutMs(100L);
        execProps.setMaxOutputBytes(1024);

        AtomicBoolean killCalled = new AtomicBoolean(false);
        AtomicBoolean destroyed = new AtomicBoolean(false);

        DockerExecutionService service = new DockerExecutionService(
                dockerConfig, execProps, new DockerCommandBuilder(dockerConfig)
        ) {
            @Override
            protected QuickCommandResult runQuickCommand(List<String> command, long timeoutMs) {
                if (command.contains("kill")) {
                    killCalled.set(true);
                }
                return new QuickCommandResult(0, "ok", "");
            }

            @Override
            protected Process startProcess(List<String> command) {
                return new FakeProcess(137, "partial\n", "", true, new ByteArrayOutputStream()) {
                    @Override
                    public Process destroyForcibly() {
                        destroyed.set(true);
                        return this;
                    }
                };
            }
        };

        LanguageConfig python = languageService.findById("python").orElseThrow();
        ExecutionResult result = service.execute(python, "while True: pass", "", "exec-timeout");

        assertThat(result.timedOut()).isTrue();
        assertThat(result.exitCode()).isEqualTo(124);
        assertThat(result.stderr()).contains("Execution timed out");
        assertThat(killCalled.get()).isTrue();
        assertThat(destroyed.get()).isTrue();
    }

    @Test
    void capturesOomMemoryLimitExitCode() {
        DockerConfig dockerConfig = new DockerConfig();
        dockerConfig.setTempDir(tempDir.toString());
        ExecutionProperties execProps = new ExecutionProperties();

        DockerExecutionService service = new DockerExecutionService(
                dockerConfig, execProps, new DockerCommandBuilder(dockerConfig)
        ) {
            @Override
            protected QuickCommandResult runQuickCommand(List<String> command, long timeoutMs) {
                return new QuickCommandResult(0, "ok", "");
            }

            @Override
            protected Process startProcess(List<String> command) {
                return new FakeProcess(137, "", "Killed", false, new ByteArrayOutputStream());
            }
        };

        LanguageConfig python = languageService.findById("python").orElseThrow();
        ExecutionResult result = service.execute(python, "a = [0]*10**9", "", "exec-oom");

        assertThat(result.timedOut()).isFalse();
        assertThat(result.exitCode()).isEqualTo(137);
        assertThat(result.stderr()).contains("Killed");
    }

    @Test
    void throwsDockerUnavailableWhenDaemonNotRunning() {
        DockerConfig dockerConfig = new DockerConfig();
        dockerConfig.setTempDir(tempDir.toString());
        ExecutionProperties execProps = new ExecutionProperties();

        DockerExecutionService service = new DockerExecutionService(
                dockerConfig, execProps, new DockerCommandBuilder(dockerConfig)
        ) {
            @Override
            protected QuickCommandResult runQuickCommand(List<String> command, long timeoutMs) {
                return new QuickCommandResult(1, "", "Docker Desktop is manually paused.");
            }
        };

        LanguageConfig python = languageService.findById("python").orElseThrow();
        assertThatThrownBy(() -> service.execute(python, "print(1)", "", "exec-no-docker"))
                .isInstanceOf(DockerUnavailableException.class);
    }

    @Test
    void truncatesOversizedOutputSafely() {
        DockerConfig dockerConfig = new DockerConfig();
        ExecutionProperties execProps = new ExecutionProperties();
        execProps.setMaxOutputBytes(16);

        DockerExecutionService service = new DockerExecutionService(
                dockerConfig, execProps, new DockerCommandBuilder(dockerConfig)
        );

        String truncated = service.truncateOutput("0123456789abcdefghijklmnopqrstuvwxyz");
        assertThat(truncated).startsWith("0123456789abcdef");
        assertThat(truncated).contains("[Output truncated");
    }

    @Test
    void concurrentEnsureImageOnlyPullsUnseenImageOnce() throws Exception {
        DockerConfig dockerConfig = new DockerConfig();
        ExecutionProperties execProps = new ExecutionProperties();
        AtomicInteger pullCount = new AtomicInteger(0);
        AtomicInteger inspectCount = new AtomicInteger(0);

        DockerExecutionService service = new DockerExecutionService(
                dockerConfig, execProps, new DockerCommandBuilder(dockerConfig)
        ) {
            @Override
            protected QuickCommandResult runQuickCommand(List<String> command, long timeoutMs) {
                if (command.size() >= 2 && "inspect".equals(command.get(2))) {
                    inspectCount.incrementAndGet();
                    return new QuickCommandResult(1, "", "No such image");
                }
                if (command.size() >= 2 && "pull".equals(command.get(1))) {
                    pullCount.incrementAndGet();
                    try {
                        Thread.sleep(60);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                    return new QuickCommandResult(0, "Pulled", "");
                }
                return new QuickCommandResult(0, "ok", "");
            }
        };

        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    service.ensureImage("golang:1.19-alpine");
                    return null;
                }));
            }
            assertThat(ready.await(2, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            for (Future<?> f : futures) {
                f.get(3, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(inspectCount.get()).isEqualTo(1);
        assertThat(pullCount.get()).isEqualTo(1);
    }

    @Test
    void killsAndRemovesContainerWhenWorkerThreadIsCancelled() {
        DockerConfig dockerConfig = new DockerConfig();
        dockerConfig.setTempDir(tempDir.toString());
        ExecutionProperties execProps = new ExecutionProperties();
        execProps.setTimeoutMs(5000L);

        AtomicBoolean killCalled = new AtomicBoolean(false);
        AtomicBoolean rmCalled = new AtomicBoolean(false);
        AtomicBoolean destroyed = new AtomicBoolean(false);

        DockerExecutionService service = new DockerExecutionService(
                dockerConfig, execProps, new DockerCommandBuilder(dockerConfig)
        ) {
            @Override
            protected QuickCommandResult runQuickCommand(List<String> command, long timeoutMs) {
                if (command.contains("kill")) {
                    killCalled.set(true);
                }
                if (command.contains("rm") && command.contains("-f")) {
                    rmCalled.set(true);
                }
                return new QuickCommandResult(0, "ok", "");
            }

            @Override
            protected Process startProcess(List<String> command) {
                return new FakeProcess(130, "", "", false, new ByteArrayOutputStream()) {
                    @Override
                    public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException {
                        throw new InterruptedException("Client cancelled");
                    }

                    @Override
                    public Process destroyForcibly() {
                        destroyed.set(true);
                        return this;
                    }
                };
            }
        };

        LanguageConfig python = languageService.findById("python").orElseThrow();
        ExecutionResult result = service.execute(python, "while True: pass", "", "exec-cancel");

        // Clear interrupt flag on test runner thread after verifying it was preserved
        boolean interrupted = Thread.interrupted();
        assertThat(interrupted).isTrue();
        assertThat(result.exitCode()).isEqualTo(130);
        assertThat(killCalled.get()).isTrue();
        assertThat(rmCalled.get()).isTrue();
        assertThat(destroyed.get()).isTrue();
        assertThat(Files.exists(tempDir.resolve("codeanywhere-exec-cancel"))).isFalse();
    }

    private static class FakeProcess extends Process {
        private final int exitCode;
        private final InputStream stdout;
        private final InputStream stderr;
        private final boolean simulateTimeout;
        private final OutputStream stdinCapture;

        FakeProcess(int exitCode, String stdout, String stderr, boolean simulateTimeout, OutputStream stdinCapture) {
            this.exitCode = exitCode;
            this.stdout = new ByteArrayInputStream(stdout.getBytes(StandardCharsets.UTF_8));
            this.stderr = new ByteArrayInputStream(stderr.getBytes(StandardCharsets.UTF_8));
            this.simulateTimeout = simulateTimeout;
            this.stdinCapture = stdinCapture;
        }

        @Override
        public OutputStream getOutputStream() {
            return stdinCapture;
        }

        @Override
        public InputStream getInputStream() {
            return stdout;
        }

        @Override
        public InputStream getErrorStream() {
            return stderr;
        }

        @Override
        public int waitFor() {
            return exitCode;
        }

        @Override
        public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException {
            return !simulateTimeout;
        }

        @Override
        public int exitValue() {
            return exitCode;
        }

        @Override
        public void destroy() {}
    }
}

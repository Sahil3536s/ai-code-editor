package com.codeanywhere.service;

import com.codeanywhere.config.DockerConfig;
import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.exception.DockerUnavailableException;
import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.model.LanguageConfig;
import com.codeanywhere.util.DockerCommandBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

@Slf4j
@Service
public class DockerExecutionService implements ExecutionWorker {

    private static final String CONTAINER_NAME_PATTERN = "^codeanywhere-[a-zA-Z0-9-]+$";
    private static final String TRUNCATION_NOTICE = "\n\n[Output truncated — exceeded maximum output size]";
    private static final Set<PosixFilePermission> DIR_PERMS = EnumSet.of(
            PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE,
            PosixFilePermission.GROUP_READ, PosixFilePermission.GROUP_EXECUTE,
            PosixFilePermission.OTHERS_READ, PosixFilePermission.OTHERS_EXECUTE
    );
    private static final Set<PosixFilePermission> FILE_PERMS = EnumSet.of(
            PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE,
            PosixFilePermission.GROUP_READ,
            PosixFilePermission.OTHERS_READ
    );

    private final DockerConfig dockerConfig;
    private final ExecutionProperties executionProperties;
    private final DockerCommandBuilder commandBuilder;
    private final Set<String> pulledImages = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, Object> imagePullLocks = new ConcurrentHashMap<>();

    private volatile boolean dockerReady = false;
    private volatile long lastDockerCheckMs = 0L;
    private static final long DOCKER_CHECK_TTL_MS = 5_000L;

    public DockerExecutionService(
            DockerConfig dockerConfig,
            ExecutionProperties executionProperties,
            DockerCommandBuilder commandBuilder
    ) {
        this.dockerConfig = dockerConfig;
        this.executionProperties = executionProperties;
        this.commandBuilder = commandBuilder;
    }

    @Override
    public ExecutionResult execute(
            LanguageConfig langConfig,
            String code,
            String stdinData,
            String executionId
    ) {
        String containerName = "codeanywhere-" + executionId;
        if (!containerName.matches(CONTAINER_NAME_PATTERN)) {
            throw new IllegalArgumentException("Invalid container name.");
        }
        Path baseTempDir = resolveBaseTempDir().toAbsolutePath().normalize();
        Path workDir = baseTempDir.resolve(containerName).normalize();
        if (!workDir.startsWith(baseTempDir)) {
            throw new IllegalStateException("Resolved execution directory escaped base directory.");
        }
        long startNs = System.nanoTime();

        try {
            assertDockerAvailable();
            prepareWorkspace(workDir, langConfig.filename(), code);
            ensureImage(langConfig.dockerImage());

            String hostCodeDir = resolveHostCodeDir(workDir, containerName);
            boolean hasStdin = stdinData != null && !stdinData.isEmpty();
            List<String> dockerCmd = commandBuilder.buildRunCommand(
                    langConfig, containerName, hostCodeDir, hasStdin
            );

            log.info("[exec:{}] lang={} image={} container={}",
                    shortId(executionId), langConfig.id(), langConfig.dockerImage(), containerName);

            ContainerRunOutcome outcome = runContainer(dockerCmd, containerName, executionId, stdinData);
            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs);

            if (!outcome.timedOut() && outcome.exitCode() != 0 && isDaemonConnectivityFailure(outcome.stderr())) {
                dockerReady = false;
                throw new DockerUnavailableException("Docker daemon became unreachable during execution.");
            }

            log.info("[done:{}] exit={} time={}ms timedOut={}",
                    shortId(executionId), outcome.exitCode(), durationMs, outcome.timedOut());

            return new ExecutionResult(
                    executionId,
                    langConfig.id(),
                    outcome.exitCode(),
                    truncateOutput(outcome.stdout()),
                    truncateOutput(outcome.stderr()),
                    outcome.timedOut(),
                    durationMs,
                    "docker"
            );
        } finally {
            cleanupWorkspace(workDir, containerName, executionId);
        }
    }

    @Override
    public boolean isAvailable() {
        return isDockerAvailable();
    }

    public boolean isDockerAvailable() {
        try {
            assertDockerAvailable();
            return true;
        } catch (DockerUnavailableException ex) {
            return false;
        }
    }

    void assertDockerAvailable() {
        long now = System.currentTimeMillis();
        if (dockerReady && (now - lastDockerCheckMs) < DOCKER_CHECK_TTL_MS) {
            return;
        }
        try {
            QuickCommandResult res = runQuickCommand(
                    commandBuilder.buildInfoCommand(),
                    dockerConfig.getInfoTimeoutMs()
            );
            if (res.exitCode() != 0 || res.stdout().isBlank() || isDaemonConnectivityFailure(res.stderr())) {
                dockerReady = false;
                throw new DockerUnavailableException(
                        "Docker is not running or paused. Please start Docker and try again."
                );
            }
            dockerReady = true;
            lastDockerCheckMs = now;
        } catch (DockerUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            dockerReady = false;
            throw new DockerUnavailableException(
                    "Docker is not running or not installed.", ex
            );
        }
    }

    void ensureImage(String image) {
        if (pulledImages.contains(image)) {
            return;
        }
        Object lock = imagePullLocks.computeIfAbsent(image, k -> new Object());
        synchronized (lock) {
            if (pulledImages.contains(image)) {
                return;
            }
            try {
                QuickCommandResult inspect = runQuickCommand(
                        commandBuilder.buildInspectImageCommand(image),
                        5_000L
                );
                if (inspect.exitCode() == 0) {
                    pulledImages.add(image);
                    return;
                }
            } catch (Exception ignored) {
                // Fall through to pull
            }

            log.info("[docker] Pulling image {} (first use)...", image);
            try {
                QuickCommandResult pull = runQuickCommand(
                        commandBuilder.buildPullImageCommand(image),
                        dockerConfig.getPullTimeoutMs()
                );
                if (pull.exitCode() != 0) {
                    if (isDaemonConnectivityFailure(pull.stderr())) {
                        dockerReady = false;
                        throw new DockerUnavailableException("Docker daemon unreachable while pulling image " + image);
                    }
                    throw new DockerUnavailableException("Failed to pull Docker image " + image);
                }
                pulledImages.add(image);
                log.info("[docker] Image {} ready.", image);
            } catch (DockerUnavailableException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new DockerUnavailableException("Failed to pull Docker image " + image, ex);
            }
        }
    }

    protected ContainerRunOutcome runContainer(
            List<String> dockerCmd,
            String containerName,
            String executionId,
            String stdinData
    ) {
        int bufferCap = executionProperties.getMaxOutputBytes() * 2;
        Process process;
        try {
            process = startProcess(dockerCmd);
        } catch (IOException ex) {
            dockerReady = false;
            throw new DockerUnavailableException("Failed to launch Docker CLI.", ex);
        }

        ByteArrayOutputStream stdoutBuf = new ByteArrayOutputStream();
        ByteArrayOutputStream stderrBuf = new ByteArrayOutputStream();

        Thread stdoutReader = Thread.ofVirtual().start(() -> readStreamCapped(process.getInputStream(), stdoutBuf, bufferCap));
        Thread stderrReader = Thread.ofVirtual().start(() -> readStreamCapped(process.getErrorStream(), stderrBuf, bufferCap));

        // Write stdin if provided and close immediately so EOF is delivered
        try (OutputStream stdinStream = process.getOutputStream()) {
            if (stdinData != null && !stdinData.isEmpty()) {
                stdinStream.write(stdinData.getBytes(StandardCharsets.UTF_8));
                stdinStream.flush();
            }
        } catch (IOException ignored) {
            // Container may have exited before reading stdin
        }

        boolean finished;
        boolean timedOut = false;
        long timeoutMs = executionProperties.getTimeoutMs();
        try {
            finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            killContainer(containerName);
            process.destroyForcibly();
            joinQuietly(stdoutReader, 1000);
            joinQuietly(stderrReader, 1000);
            return new ContainerRunOutcome(
                    stdoutBuf.toString(StandardCharsets.UTF_8),
                    stderrBuf.toString(StandardCharsets.UTF_8) + "\n\nExecution cancelled.",
                    130,
                    false
            );
        }

        int exitCode;
        if (!finished) {
            timedOut = true;
            log.warn("[timeout:{}] Killing {} after {}ms", shortId(executionId), containerName, timeoutMs);
            killContainer(containerName);
            process.destroyForcibly();
            exitCode = 124;
        } else {
            exitCode = process.exitValue();
        }

        joinQuietly(stdoutReader, 2000);
        joinQuietly(stderrReader, 2000);

        String stdout = stdoutBuf.toString(StandardCharsets.UTF_8);
        String stderr = stderrBuf.toString(StandardCharsets.UTF_8);
        if (timedOut) {
            stderr = stderr + String.format("\n\n⏱  Execution timed out after %.1fs.", timeoutMs / 1000.0);
        }

        return new ContainerRunOutcome(stdout, stderr, exitCode, timedOut);
    }

    protected Process startProcess(List<String> command) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(command);
        Map<String, String> env = pb.environment();
        env.clear();
        env.putAll(commandBuilder.buildSafeDockerEnv());
        return pb.start();
    }

    protected QuickCommandResult runQuickCommand(List<String> command, long timeoutMs)
            throws IOException, InterruptedException {
        Process process = startProcess(command);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();

        Thread outReader = Thread.ofVirtual().start(() -> readStreamCapped(process.getInputStream(), out, 16_384));
        Thread errReader = Thread.ofVirtual().start(() -> readStreamCapped(process.getErrorStream(), err, 16_384));

        boolean done = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
        if (!done) {
            process.destroyForcibly();
            joinQuietly(outReader, 1000);
            joinQuietly(errReader, 1000);
            return new QuickCommandResult(124, out.toString(StandardCharsets.UTF_8), "Command timed out");
        }
        joinQuietly(outReader, 1000);
        joinQuietly(errReader, 1000);
        return new QuickCommandResult(
                process.exitValue(),
                out.toString(StandardCharsets.UTF_8),
                err.toString(StandardCharsets.UTF_8)
        );
    }

    private void killContainer(String containerName) {
        boolean wasInterrupted = Thread.interrupted();
        try {
            runQuickCommand(commandBuilder.buildKillCommand(containerName), 5_000L);
        } catch (Exception ignored) {
            // Best-effort daemon kill
        } finally {
            if (wasInterrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void cleanupWorkspace(Path workDir, String containerName, String executionId) {
        boolean wasInterrupted = Thread.interrupted();
        try {
            try {
                if (Files.exists(workDir)) {
                    try (Stream<Path> walk = Files.walk(workDir)) {
                        walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                            try {
                                Files.deleteIfExists(path);
                            } catch (IOException e) {
                                log.warn("[cleanup:{}] Failed to delete {}: {}", shortId(executionId), path, e.getMessage());
                            }
                        });
                    }
                }
            } catch (IOException ex) {
                log.warn("[cleanup:{}] Workspace removal failed: {}", shortId(executionId), ex.getMessage());
            }

            try {
                runQuickCommand(commandBuilder.buildForceRemoveCommand(containerName), 5_000L);
            } catch (Exception ignored) {
                // Expected when --rm already removed the container
            }
        } finally {
            if (wasInterrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void prepareWorkspace(Path workDir, String filename, String code) {
        try {
            Files.createDirectories(workDir);
            applyPosixPermissionsIfSupported(workDir, DIR_PERMS);
            Path sourceFile = workDir.resolve(filename).normalize();
            if (!sourceFile.startsWith(workDir)) {
                throw new IllegalStateException("Invalid source filename path.");
            }
            Files.writeString(sourceFile, code, StandardCharsets.UTF_8);
            applyPosixPermissionsIfSupported(sourceFile, FILE_PERMS);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to prepare execution workspace", ex);
        }
    }

    private void applyPosixPermissionsIfSupported(Path path, Set<PosixFilePermission> perms) {
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            try {
                Files.setPosixFilePermissions(path, perms);
            } catch (IOException ignored) {
                // Best effort on POSIX systems
            }
        }
    }

    private Path resolveBaseTempDir() {
        String configured = dockerConfig.getTempDir();
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        return Path.of(System.getProperty("java.io.tmpdir"), "codeanywhere-workspaces");
    }

    private String resolveHostCodeDir(Path workDir, String containerName) {
        String hostTempDir = dockerConfig.getHostTempDir();
        if (hostTempDir != null && !hostTempDir.isBlank()) {
            String base = hostTempDir.endsWith("/") || hostTempDir.endsWith("\\")
                    ? hostTempDir.substring(0, hostTempDir.length() - 1)
                    : hostTempDir;
            return base + "/" + containerName;
        }
        return workDir.toAbsolutePath().toString();
    }

    private static void readStreamCapped(InputStream inputStream, ByteArrayOutputStream buffer, int maxBytes) {
        byte[] chunk = new byte[4096];
        int total = 0;
        try (inputStream) {
            int read;
            while ((read = inputStream.read(chunk)) != -1) {
                int remaining = maxBytes - total;
                if (remaining > 0) {
                    int toWrite = Math.min(read, remaining);
                    buffer.write(chunk, 0, toWrite);
                    total += toWrite;
                }
            }
        } catch (IOException ignored) {
            // Stream closed on process termination
        }
    }

    private static void joinQuietly(Thread thread, long waitMs) {
        try {
            thread.join(waitMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    String truncateOutput(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        int maxBytes = executionProperties.getMaxOutputBytes();
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= maxBytes) {
            return text;
        }
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.IGNORE)
                .onUnmappableCharacter(CodingErrorAction.IGNORE);
        ByteBuffer bb = ByteBuffer.wrap(bytes, 0, maxBytes);
        CharBuffer cb = CharBuffer.allocate(maxBytes);
        decoder.decode(bb, cb, true);
        decoder.flush(cb);
        return cb.flip().toString() + TRUNCATION_NOTICE;
    }

    private boolean isDaemonConnectivityFailure(String stderr) {
        if (stderr == null || stderr.isBlank()) {
            return false;
        }
        String lower = stderr.toLowerCase();
        return lower.contains("cannot connect to the docker daemon")
                || lower.contains("is the docker daemon running")
                || lower.contains("docker desktop is manually paused")
                || lower.contains("error during connect")
                || lower.contains("the system cannot find the file specified");
    }

    private static String shortId(String id) {
        return id != null && id.length() >= 8 ? id.substring(0, 8) : String.valueOf(id);
    }

    public record ContainerRunOutcome(String stdout, String stderr, int exitCode, boolean timedOut) {}

    public record QuickCommandResult(int exitCode, String stdout, String stderr) {}
}

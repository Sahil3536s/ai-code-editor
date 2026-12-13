package com.codeanywhere.util;

import com.codeanywhere.config.DockerConfig;
import com.codeanywhere.model.LanguageConfig;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class DockerCommandBuilder {

    private static final List<String> SAFE_ENV_KEYS = List.of(
            "PATH", "HOME",
            "DOCKER_HOST", "DOCKER_TLS_VERIFY", "DOCKER_CERT_PATH", "DOCKER_CONFIG", "DOCKER_CONTEXT",
            "USERPROFILE", "LOCALAPPDATA", "APPDATA", "SystemRoot", "TEMP", "TMP"
    );

    private final DockerConfig dockerConfig;

    public DockerCommandBuilder(DockerConfig dockerConfig) {
        this.dockerConfig = dockerConfig;
    }

    public List<String> buildRunCommand(
            LanguageConfig langConfig,
            String containerName,
            String hostCodeDir,
            boolean hasStdin
    ) {
        List<String> cmd = new ArrayList<>();
        cmd.add(dockerConfig.getExecutable());
        cmd.add("run");

        // Lifecycle
        cmd.add("--rm");
        cmd.add("--name=" + containerName);

        // Network isolation
        cmd.add("--network=none");

        // Resource limits
        cmd.add("--memory=" + dockerConfig.getMemoryLimit());
        cmd.add("--memory-swap=" + dockerConfig.getMemoryLimit());
        cmd.add("--cpus=" + dockerConfig.getCpuLimit());
        cmd.add("--pids-limit=" + dockerConfig.getPidsLimit());
        cmd.add("--ulimit=nofile=" + dockerConfig.getMaxOpenFiles() + ":" + dockerConfig.getMaxOpenFiles());

        // Immutable root FS + limited writable tmpfs + read-only code mount
        cmd.add("--read-only");
        // Explicit exec allows compiled binaries in /tmp (C, C++, Rust, Go) while keeping root FS read-only and nosuid,nodev
        cmd.add(String.format(
                "--tmpfs=/tmp:size=%dm,nosuid,nodev,exec,uid=%d,gid=%d",
                dockerConfig.getTmpfsSizeMb(),
                dockerConfig.getUid(),
                dockerConfig.getGid()
        ));
        cmd.add("-v");
        cmd.add(hostCodeDir + ":/code:ro");

        // Non-root identity and dropped capabilities
        cmd.add("--user=" + dockerConfig.getUid() + ":" + dockerConfig.getGid());
        cmd.add("--security-opt=no-new-privileges");
        cmd.add("--cap-drop=ALL");

        // I/O
        if (hasStdin) {
            cmd.add("-i");
        }
        cmd.add("--log-driver=none");

        // Explicit safe HOME only (never forward host secrets)
        cmd.add("-e");
        cmd.add("HOME=/tmp");

        // Image and language command
        cmd.add(langConfig.dockerImage());
        cmd.addAll(langConfig.runCommand());

        return List.copyOf(cmd);
    }

    public List<String> buildInfoCommand() {
        return List.of(dockerConfig.getExecutable(), "info", "--format", "{{.ServerVersion}}");
    }

    public List<String> buildInspectImageCommand(String image) {
        return List.of(dockerConfig.getExecutable(), "image", "inspect", "--format", "{{.Id}}", image);
    }

    public List<String> buildPullImageCommand(String image) {
        return List.of(dockerConfig.getExecutable(), "pull", image);
    }

    public List<String> buildKillCommand(String containerName) {
        return List.of(dockerConfig.getExecutable(), "kill", containerName);
    }

    public List<String> buildForceRemoveCommand(String containerName) {
        return List.of(dockerConfig.getExecutable(), "rm", "-f", containerName);
    }

    public Map<String, String> buildSafeDockerEnv() {
        Map<String, String> safe = new LinkedHashMap<>();
        for (String key : SAFE_ENV_KEYS) {
            String value = System.getenv(key);
            if (value != null && !value.isBlank()) {
                safe.put(key, value);
            }
        }
        return safe;
    }
}

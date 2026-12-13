package com.codeanywhere.util;

import com.codeanywhere.config.DockerConfig;
import com.codeanywhere.model.LanguageConfig;
import com.codeanywhere.service.LanguageService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DockerCommandBuilderTest {

    private final LanguageService languageService = new LanguageService();

    @Test
    void buildRunCommandContainsAllSecurityFlagsAndNoDangerousFlags() {
        DockerConfig config = new DockerConfig();
        config.setExecutable("docker");
        config.setMemoryLimit("128m");
        config.setCpuLimit("0.5");
        config.setPidsLimit(64);
        config.setMaxOpenFiles(512);
        config.setTmpfsSizeMb(32);
        config.setUid(65534);
        config.setGid(65534);

        DockerCommandBuilder builder = new DockerCommandBuilder(config);
        LanguageConfig python = languageService.findById("python").orElseThrow();

        List<String> cmd = builder.buildRunCommand(python, "codeanywhere-123", "/tmp/codeanywhere-123", false);

        assertThat(cmd).containsExactly(
                "docker", "run",
                "--rm",
                "--name=codeanywhere-123",
                "--network=none",
                "--memory=128m",
                "--memory-swap=128m",
                "--cpus=0.5",
                "--pids-limit=64",
                "--ulimit=nofile=512:512",
                "--read-only",
                "--tmpfs=/tmp:size=32m,nosuid,nodev,exec,uid=65534,gid=65534",
                "-v", "/tmp/codeanywhere-123:/code:ro",
                "--user=65534:65534",
                "--security-opt=no-new-privileges",
                "--cap-drop=ALL",
                "--log-driver=none",
                "-e", "HOME=/tmp",
                "python:3.11-slim",
                "python", "-u", "/code/main.py"
        );

        assertThat(cmd).doesNotContain("--privileged", "--net=host", "--pid=host", "--ipc=host", "-i");
        assertThat(String.join(" ", cmd)).doesNotContain("docker.sock");
    }

    @Test
    void buildRunCommandIncludesInteractiveFlagOnlyWhenStdinPresent() {
        DockerCommandBuilder builder = new DockerCommandBuilder(new DockerConfig());
        LanguageConfig python = languageService.findById("python").orElseThrow();

        List<String> withStdin = builder.buildRunCommand(python, "c1", "/tmp/c1", true);
        List<String> withoutStdin = builder.buildRunCommand(python, "c2", "/tmp/c2", false);

        assertThat(withStdin).contains("-i");
        assertThat(withoutStdin).doesNotContain("-i");
    }

    @Test
    void buildSafeDockerEnvExcludesSecrets() {
        DockerCommandBuilder builder = new DockerCommandBuilder(new DockerConfig());
        Map<String, String> env = builder.buildSafeDockerEnv();
        assertThat(env).doesNotContainKeys("GEMINI_API_KEY", "SPRING_DATASOURCE_PASSWORD");
    }
}

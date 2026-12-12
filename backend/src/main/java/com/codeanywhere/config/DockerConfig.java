package com.codeanywhere.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "app.docker")
public class DockerConfig {
    private String executable = "docker";
    private String memoryLimit = "128m";
    private String cpuLimit = "0.5";
    private int pidsLimit = 64;
    private int maxOpenFiles = 512;
    private int tmpfsSizeMb = 32;
    private int uid = 65534;
    private int gid = 65534;
    private String tempDir = "";
    private String hostTempDir = "";
    private long pullTimeoutMs = 300_000L;
    private long infoTimeoutMs = 6_000L;
}

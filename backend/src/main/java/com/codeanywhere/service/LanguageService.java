package com.codeanywhere.service;

import com.codeanywhere.dto.LanguageInfo;
import com.codeanywhere.model.LanguageConfig;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class LanguageService {

    private final Map<String, LanguageConfig> registry;

    public LanguageService() {
        Map<String, LanguageConfig> map = new LinkedHashMap<>();

        register(map, new LanguageConfig(
                "python",
                "Python 3.11",
                "3.11.18",
                ".py",
                "main.py",
                "python",
                "python:3.11-slim",
                () -> List.of("python", "-u", "/code/main.py"),
                false,
                "python",
                "3.10.0"
        ));

        register(map, new LanguageConfig(
                "javascript",
                "JavaScript (Node 20)",
                "20.20.2",
                ".js",
                "main.js",
                "javascript",
                "node:20-slim",
                () -> List.of("node", "/code/main.js"),
                false,
                "javascript",
                "18.15.0"
        ));

        register(map, new LanguageConfig(
                "typescript",
                "TypeScript (Deno 2.1.4)",
                "2.1.4 (TS 5.6.2)",
                ".ts",
                "main.ts",
                "typescript",
                "denoland/deno:2.1.4",
                () -> List.of(
                        "sh", "-c",
                        compileAndRun(
                                "NO_COLOR=1 DENO_DIR=/tmp/deno deno check --no-lock /code/main.ts",
                                "NO_COLOR=1 DENO_DIR=/tmp/deno deno run --no-remote --allow-read=/code /code/main.ts"
                        )
                ),
                false,
                "typescript",
                "5.0.3"
        ));

        register(map, new LanguageConfig(
                "java",
                "Java 21",
                "21.0.13.1",
                ".java",
                "Main.java",
                "java",
                "eclipse-temurin:21-jdk-alpine",
                () -> List.of(
                        "sh", "-c",
                        compileAndRun(
                                "mkdir -p /tmp/out && javac /code/Main.java -d /tmp/out",
                                "java -cp /tmp/out Main"
                        )
                ),
                false,
                "java",
                "15.0.2"
        ));

        register(map, new LanguageConfig(
                "cpp",
                "C++ (GCC 12)",
                "12.5.0",
                ".cpp",
                "main.cpp",
                "cpp",
                "gcc:12",
                () -> List.of(
                        "sh", "-c",
                        compileAndRun(
                                "g++ -O2 -Wall -o /tmp/prog /code/main.cpp",
                                "/tmp/prog"
                        )
                ),
                false,
                "c++",
                "10.2.0"
        ));

        register(map, new LanguageConfig(
                "c",
                "C (GCC 12)",
                "12.5.0",
                ".c",
                "main.c",
                "c",
                "gcc:12",
                () -> List.of(
                        "sh", "-c",
                        compileAndRun(
                                "gcc -O2 -Wall -o /tmp/prog /code/main.c",
                                "/tmp/prog"
                        )
                ),
                false,
                "c",
                "10.2.0"
        ));

        register(map, new LanguageConfig(
                "go",
                "Go 1.19",
                "1.19.13",
                ".go",
                "main.go",
                "go",
                "golang:1.19-alpine",
                () -> List.of(
                        "sh", "-c",
                        compileAndRun(
                                "HOME=/tmp GOPATH=/tmp/go GOCACHE=/tmp/gocache GOMAXPROCS=1 go build -p 1 -o /tmp/prog /code/main.go",
                                "GOMAXPROCS=1 /tmp/prog"
                        )
                ),
                false,
                "go",
                "1.16.2"
        ));

        register(map, new LanguageConfig(
                "rust",
                "Rust 1.84",
                "1.84.1",
                ".rs",
                "main.rs",
                "rust",
                "rust:1.84-slim",
                () -> List.of(
                        "sh", "-c",
                        compileAndRun(
                                "rustc /code/main.rs -o /tmp/prog",
                                "/tmp/prog"
                        )
                ),
                false,
                "rust",
                "1.50.0"
        ));

        register(map, new LanguageConfig(
                "ruby",
                "Ruby 3.3",
                "3.3.14",
                ".rb",
                "main.rb",
                "ruby",
                "ruby:3.3-slim",
                () -> List.of("ruby", "/code/main.rb"),
                false,
                "ruby",
                "3.0.1"
        ));

        register(map, new LanguageConfig(
                "php",
                "PHP 8.3",
                "8.3.37",
                ".php",
                "main.php",
                "php",
                "php:8.3-cli-alpine",
                () -> List.of("php", "/code/main.php"),
                false,
                "php",
                "8.2.3"
        ));

        register(map, new LanguageConfig(
                "react",
                "React / HTML",
                "React 18 (Browser Preview)",
                ".jsx",
                "App.jsx",
                "javascript",
                null,
                null,
                true,
                null,
                null
        ));

        this.registry = Collections.unmodifiableMap(map);
    }

    private static void register(Map<String, LanguageConfig> map, LanguageConfig config) {
        map.put(config.id(), config);
    }

    private static String compileAndRun(String compileCmd, String runCmd) {
        return compileCmd + " >/tmp/cerr 2>&1\n"
                + "if [ $? -ne 0 ]; then printf 'Compilation error:\\n'; cat /tmp/cerr; exit 1; fi\n"
                + runCmd;
    }

    public Optional<LanguageConfig> findById(String language) {
        if (language == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(registry.get(language.trim().toLowerCase()));
    }

    public List<LanguageInfo> getSupportedLanguages() {
        return registry.values().stream()
                .filter(cfg -> !cfg.isWeb())
                .map(cfg -> new LanguageInfo(cfg.id(), cfg.label(), cfg.runtimeVersion(), cfg.extension(), cfg.monacoLang()))
                .toList();
    }

    public List<String> getSupportedLanguageKeys() {
        return registry.values().stream()
                .filter(cfg -> !cfg.isWeb())
                .map(LanguageConfig::id)
                .toList();
    }
}

package com.codeanywhere.service;

import com.codeanywhere.config.ExecutionProperties;
import com.codeanywhere.config.PistonProperties;
import com.codeanywhere.exception.PistonUnavailableException;
import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.model.LanguageConfig;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class PistonExecutionService {

    private static final String TRUNCATION_NOTICE = "\n\n[Output truncated — exceeded maximum output size]";

    private final RestClient pistonRestClient;
    private final PistonProperties pistonProperties;
    private final ExecutionProperties executionProperties;

    public PistonExecutionService(
            @Qualifier("pistonRestClient") RestClient pistonRestClient,
            PistonProperties pistonProperties,
            ExecutionProperties executionProperties
    ) {
        this.pistonRestClient = pistonRestClient;
        this.pistonProperties = pistonProperties;
        this.executionProperties = executionProperties;
    }

    public ExecutionResult execute(
            LanguageConfig langConfig,
            String code,
            String stdinData,
            String executionId
    ) {
        if (langConfig.pistonLanguage() == null || langConfig.pistonVersion() == null) {
            throw new PistonUnavailableException(
                    "Piston fallback is not supported for language: " + langConfig.id()
            );
        }
        if (pistonProperties.getApiUrl() == null || pistonProperties.getApiUrl().isBlank()) {
            throw new PistonUnavailableException(
                    "Piston fallback endpoint is not configured."
            );
        }

        long startNs = System.nanoTime();
        Map<String, Object> payload = Map.of(
                "language", langConfig.pistonLanguage(),
                "version", langConfig.pistonVersion(),
                "files", List.of(Map.of(
                        "name", langConfig.filename(),
                        "content", code
                )),
                "stdin", stdinData == null ? "" : stdinData
        );

        PistonApiResponse response;
        try {
            RestClient.RequestBodySpec req = pistonRestClient.post()
                    .uri(pistonProperties.getApiUrl())
                    .contentType(MediaType.APPLICATION_JSON);
            if (pistonProperties.getApiKey() != null && !pistonProperties.getApiKey().isBlank()) {
                req = req.header("Authorization", pistonProperties.getApiKey().trim());
            }
            response = req
                    .body(payload)
                    .retrieve()
                    .body(PistonApiResponse.class);
        } catch (HttpStatusCodeException ex) {
            int status = ex.getStatusCode().value();
            if (status == 401 || status == 403) {
                log.warn("[piston:{}] Piston API rejected authorization (HTTP {}). Configure PISTON_API_KEY or a self-hosted PISTON_API_URL.",
                        executionId, status);
            } else {
                log.warn("[piston:{}] Piston API returned HTTP {}: {}", executionId, status, ex.getStatusText());
            }
            throw new PistonUnavailableException(
                    "Code execution unavailable: Docker is offline and Piston fallback failed.", ex
            );
        } catch (RestClientException ex) {
            log.warn("[piston:{}] Piston API request failed: {}", executionId, ex.getMessage());
            throw new PistonUnavailableException(
                    "Code execution unavailable: Docker is offline and Piston fallback failed.", ex
            );
        }

        if (response == null || response.run() == null) {
            throw new PistonUnavailableException(
                    "Code execution unavailable: Invalid response received from Piston fallback."
            );
        }

        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs);

        // Check compile stage first (compiled languages on Piston)
        PistonStage compile = response.compile();
        if (compile != null && compile.code() != null && compile.code() != 0) {
            String compileErr = firstNonBlank(compile.stderr(), compile.output(), compile.stdout(), "Compilation failed.");
            return new ExecutionResult(
                    executionId,
                    langConfig.id(),
                    compile.code(),
                    truncateOutput("Compilation error:\n" + compileErr),
                    truncateOutput(compile.stderr()),
                    false,
                    durationMs,
                    "piston"
            );
        }

        PistonStage run = response.run();
        int exitCode = run.code() != null ? run.code() : 0;
        boolean timedOut = "SIGKILL".equalsIgnoreCase(run.signal())
                && run.message() != null
                && run.message().toLowerCase().contains("time");

        if (timedOut) {
            exitCode = 124;
        }

        String stdout = run.stdout() != null ? run.stdout() : (run.output() != null ? run.output() : "");
        String stderr = run.stderr() != null ? run.stderr() : "";

        return new ExecutionResult(
                executionId,
                langConfig.id(),
                exitCode,
                truncateOutput(stdout),
                truncateOutput(stderr),
                timedOut,
                durationMs,
                "piston"
        );
    }

    private String truncateOutput(String text) {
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

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return "";
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PistonApiResponse(
            String language,
            String version,
            PistonStage compile,
            PistonStage run
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PistonStage(
            String stdout,
            String stderr,
            String output,
            Integer code,
            String signal,
            String message
    ) {}
}

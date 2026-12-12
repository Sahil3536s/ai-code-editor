package com.codeanywhere.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000L;

    private final RateLimitProperties properties;
    private final ConcurrentHashMap<String, Deque<Long>> requestLogs = new ConcurrentHashMap<>();

    public RateLimitFilter(RateLimitProperties properties) {
        this.properties = properties;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!properties.isEnabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        String clientIp = extractClientIp(request);

        if ("/api/health".equals(path) && isLocalIp(clientIp)) {
            filterChain.doFilter(request, response);
            return;
        }

        String bucket;
        int limit;
        if ("/api/execute".equals(path)) {
            bucket = "execute:" + clientIp;
            limit = properties.getExecutePerMinute();
        } else if (path.startsWith("/api/ai/")) {
            bucket = "ai:" + clientIp;
            limit = properties.getAiPerMinute();
        } else {
            bucket = "general:" + clientIp;
            limit = properties.getGeneralPerMinute();
        }

        long now = System.currentTimeMillis();
        Deque<Long> timestamps = requestLogs.computeIfAbsent(bucket, k -> new ArrayDeque<>());

        int currentCount;
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && (now - timestamps.peekFirst()) >= WINDOW_MS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= limit) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
                response.setHeader("X-RateLimit-Remaining", "0");
                response.getWriter().write(
                        "{\"success\":false,\"errorType\":\"RATE_LIMITED\",\"error\":\"Rate limit exceeded. Max " +
                                limit + " requests per minute.\"}"
                );
                return;
            }
            timestamps.addLast(now);
            currentCount = timestamps.size();
        }

        response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, limit - currentCount)));
        filterChain.doFilter(request, response);
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }

    private boolean isLocalIp(String ip) {
        return "127.0.0.1".equals(ip) || "::1".equals(ip) || "0:0:0:0:0:0:0:1".equals(ip);
    }

    @Data
    @Component
    @ConfigurationProperties(prefix = "app.rate-limit")
    public static class RateLimitProperties {
        private boolean enabled = true;
        private int executePerMinute = 15;
        private int generalPerMinute = 60;
        private int aiPerMinute = 20;
    }
}

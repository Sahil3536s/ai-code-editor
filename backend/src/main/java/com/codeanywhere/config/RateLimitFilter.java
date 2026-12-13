package com.codeanywhere.config;

import jakarta.annotation.PreDestroy;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Data;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000L;

    private final RateLimitProperties properties;
    private final boolean workerMode;
    private final ConcurrentHashMap<String, RateBucket> buckets = new ConcurrentHashMap<>();
    private final ScheduledExecutorService cleanupScheduler;

    public RateLimitFilter(RateLimitProperties properties) {
        this(properties, false);
    }

    @Autowired
    public RateLimitFilter(RateLimitProperties properties, ObjectProvider<ExecutionProperties> executionPropertiesProvider) {
        this(properties, executionPropertiesProvider.getIfAvailable() != null
                && executionPropertiesProvider.getIfAvailable().isWorkerEnabled());
    }

    RateLimitFilter(RateLimitProperties properties, boolean workerMode) {
        this.properties = properties;
        this.workerMode = workerMode;
        this.cleanupScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "rate-limit-cleanup");
            t.setDaemon(true);
            return t;
        });
        long cleanupIntervalMs = Math.max(10_000L, properties.getBucketExpiryMs() / 2);
        this.cleanupScheduler.scheduleAtFixedRate(
                this::evictExpiredBuckets,
                cleanupIntervalMs,
                cleanupIntervalMs,
                TimeUnit.MILLISECONDS
        );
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
        String clientIp = resolveClientIp(request);

        if (("/api/health".equals(path) || "/actuator/health".equals(path)) && isLocalIp(clientIp)) {
            filterChain.doFilter(request, response);
            return;
        }

        // Internal worker RPC is authenticated via X-Worker-Token on an internal network; do not throttle all backend traffic behind a single bridge IP.
        if (workerMode && path.startsWith("/internal/")) {
            filterChain.doFilter(request, response);
            return;
        }

        String bucketKey;
        int limit;
        if ("/api/execute".equals(path)) {
            bucketKey = "execute:" + clientIp;
            limit = Math.max(1, properties.getExecutePerMinute());
        } else if (path.startsWith("/api/ai/")) {
            bucketKey = "ai:" + clientIp;
            limit = Math.max(1, properties.getAiPerMinute());
        } else {
            bucketKey = "general:" + clientIp;
            limit = Math.max(1, properties.getGeneralPerMinute());
        }

        long now = System.currentTimeMillis();
        ensureCapacity(now);

        RateBucket bucket = buckets.computeIfAbsent(bucketKey, k -> new RateBucket(now));
        int currentCount;
        long retryAfterSeconds = 1L;

        synchronized (bucket) {
            bucket.lastSeenMs = now;
            while (!bucket.timestamps.isEmpty() && (now - bucket.timestamps.peekFirst()) >= WINDOW_MS) {
                bucket.timestamps.pollFirst();
            }
            if (bucket.timestamps.size() >= limit) {
                long oldest = bucket.timestamps.peekFirst() != null ? bucket.timestamps.peekFirst() : now;
                long waitMs = Math.max(1_000L, WINDOW_MS - (now - oldest));
                retryAfterSeconds = (waitMs + 999L) / 1000L;

                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
                response.setHeader("X-RateLimit-Remaining", "0");
                response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
                response.getWriter().write(buildRateLimitErrorJson(limit, path));
                return;
            }
            bucket.timestamps.addLast(now);
            currentCount = bucket.timestamps.size();
        }

        response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, limit - currentCount)));
        filterChain.doFilter(request, response);
    }

    String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = normalizeIp(request.getRemoteAddr());
        if (remoteAddr == null) {
            return "unknown";
        }

        List<String> trustedProxies = properties.getTrustedProxyList();
        if (trustedProxies.isEmpty() || !isTrustedProxy(remoteAddr, trustedProxies)) {
            return remoteAddr;
        }

        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded == null || forwarded.isBlank()) {
            return remoteAddr;
        }

        // Walk right-to-left so spoofed leftmost X-Forwarded-For entries cannot bypass limits.
        String[] hops = forwarded.split(",");
        for (int i = hops.length - 1; i >= 0; i--) {
            String candidate = normalizeIp(hops[i]);
            if (candidate != null && !isTrustedProxy(candidate, trustedProxies)) {
                return candidate;
            }
        }
        return remoteAddr;
    }

    private void ensureCapacity(long now) {
        int maxBuckets = Math.max(100, properties.getMaxTrackedBuckets());
        if (buckets.size() < maxBuckets) {
            return;
        }
        evictExpiredBuckets(now);
        if (buckets.size() >= maxBuckets) {
            int batchRemove = Math.max(1, (buckets.size() - maxBuckets) + Math.max(1, maxBuckets / 10));
            buckets.entrySet().stream()
                    .sorted(Comparator.comparingLong(e -> e.getValue().lastSeenMs))
                    .limit(batchRemove)
                    .map(Map.Entry::getKey)
                    .toList()
                    .forEach(buckets::remove);
        }
    }

    void evictExpiredBuckets() {
        evictExpiredBuckets(System.currentTimeMillis());
    }

    private void evictExpiredBuckets(long now) {
        long expiryMs = Math.max(WINDOW_MS, properties.getBucketExpiryMs());
        buckets.entrySet().removeIf(entry -> (now - entry.getValue().lastSeenMs) >= expiryMs);
    }

    int getTrackedBucketCount() {
        return buckets.size();
    }

    private static String normalizeIp(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static boolean isTrustedProxy(String ip, List<String> trustedProxies) {
        for (String rule : trustedProxies) {
            if (matchesIpOrCidr(ip, rule)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesIpOrCidr(String ip, String rule) {
        if (rule.equals(ip)) {
            return true;
        }
        int slashIdx = rule.indexOf('/');
        if (slashIdx == -1) {
            return false;
        }
        try {
            String networkPart = rule.substring(0, slashIdx);
            int prefixLen = Integer.parseInt(rule.substring(slashIdx + 1));
            byte[] targetBytes = InetAddress.getByName(ip).getAddress();
            byte[] networkBytes = InetAddress.getByName(networkPart).getAddress();
            if (targetBytes.length != networkBytes.length) {
                return false;
            }
            if (prefixLen < 0 || prefixLen > targetBytes.length * 8) {
                return false;
            }
            int fullBytes = prefixLen / 8;
            int remainingBits = prefixLen % 8;
            for (int i = 0; i < fullBytes; i++) {
                if (targetBytes[i] != networkBytes[i]) {
                    return false;
                }
            }
            if (remainingBits > 0 && fullBytes < targetBytes.length) {
                int mask = (0xFF << (8 - remainingBits)) & 0xFF;
                return (targetBytes[fullBytes] & mask) == (networkBytes[fullBytes] & mask);
            }
            return true;
        } catch (UnknownHostException | NumberFormatException ex) {
            return false;
        }
    }

    private static boolean isLocalIp(String ip) {
        return "127.0.0.1".equals(ip) || "::1".equals(ip) || "0:0:0:0:0:0:0:1".equals(ip);
    }

    private static String buildRateLimitErrorJson(int limit, String path) {
        String safePath = path == null ? "" : path.replace("\"", "\\\"");
        return String.format(
                "{\"success\":false,\"status\":429,\"errorType\":\"RATE_LIMITED\"," +
                        "\"error\":\"Rate limit exceeded. Max %d requests per minute.\",\"path\":\"%s\",\"timestamp\":\"%s\"}",
                limit, safePath, Instant.now()
        );
    }

    @PreDestroy
    public void shutdown() {
        cleanupScheduler.shutdownNow();
    }

    private static final class RateBucket {
        final Deque<Long> timestamps = new ArrayDeque<>();
        volatile long lastSeenMs;

        RateBucket(long now) {
            this.lastSeenMs = now;
        }
    }

    @Data
    @Component
    @ConfigurationProperties(prefix = "app.rate-limit")
    public static class RateLimitProperties {
        private boolean enabled = true;
        private int executePerMinute = 15;
        private int generalPerMinute = 60;
        private int aiPerMinute = 20;
        private int maxTrackedBuckets = 10_000;
        private long bucketExpiryMs = 300_000L;
        private String trustedProxies = "";

        public List<String> getTrustedProxyList() {
            if (trustedProxies == null || trustedProxies.isBlank()) {
                return List.of();
            }
            List<String> list = new ArrayList<>();
            for (String s : trustedProxies.split(",")) {
                String trimmed = s.trim();
                if (!trimmed.isEmpty()) {
                    list.add(trimmed);
                }
            }
            return list;
        }
    }
}

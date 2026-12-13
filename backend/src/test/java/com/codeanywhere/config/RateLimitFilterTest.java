package com.codeanywhere.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class RateLimitFilterTest {

    @Test
    void ignoresSpoofedXForwardedForWhenProxyNotTrusted() throws Exception {
        RateLimitFilter.RateLimitProperties props = new RateLimitFilter.RateLimitProperties();
        props.setEnabled(true);
        props.setExecutePerMinute(2);
        props.setTrustedProxies("");

        RateLimitFilter filter = new RateLimitFilter(props);
        try {
            FilterChain chain = mock(FilterChain.class);

            for (int i = 0; i < 2; i++) {
                MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/execute");
                req.setRemoteAddr("198.51.100.10");
                // Attacker tries to spoof a different IP per request
                req.addHeader("X-Forwarded-For", "203.0.113." + i);
                MockHttpServletResponse res = new MockHttpServletResponse();
                filter.doFilter(req, res, chain);
                assertThat(res.getStatus()).isEqualTo(200);
            }

            MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/execute");
            blockedReq.setRemoteAddr("198.51.100.10");
            blockedReq.addHeader("X-Forwarded-For", "203.0.113.99");
            MockHttpServletResponse blockedRes = new MockHttpServletResponse();
            filter.doFilter(blockedReq, blockedRes, chain);

            assertThat(blockedRes.getStatus()).isEqualTo(429);
            assertThat(blockedRes.getHeader("Retry-After")).isNotBlank();
            assertThat(blockedRes.getContentAsString()).contains("RATE_LIMITED");
        } finally {
            filter.shutdown();
        }
    }

    @Test
    void trustsXForwardedForRightToLeftOnlyBehindTrustedProxy() {
        RateLimitFilter.RateLimitProperties props = new RateLimitFilter.RateLimitProperties();
        props.setTrustedProxies("127.0.0.1,10.0.0.0/8");

        RateLimitFilter filter = new RateLimitFilter(props);
        try {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/execute");
            req.setRemoteAddr("10.1.2.3");
            // Leftmost IP is spoofed by client; rightmost non-trusted IP is real client
            req.addHeader("X-Forwarded-For", "1.1.1.1, 203.0.113.45, 10.0.0.2");

            assertThat(filter.resolveClientIp(req)).isEqualTo("203.0.113.45");
        } finally {
            filter.shutdown();
        }
    }

    @Test
    void boundsTrackedIpBucketsUnderHighCardinality() throws Exception {
        RateLimitFilter.RateLimitProperties props = new RateLimitFilter.RateLimitProperties();
        props.setEnabled(true);
        props.setGeneralPerMinute(10);
        props.setMaxTrackedBuckets(100);

        RateLimitFilter filter = new RateLimitFilter(props);
        try {
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 250; i++) {
                MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/languages");
                req.setRemoteAddr("192.0.2." + (i % 250));
                filter.doFilter(req, new MockHttpServletResponse(), chain);
            }
            assertThat(filter.getTrackedBucketCount()).isLessThanOrEqualTo(100);
        } finally {
            filter.shutdown();
        }
    }

    @Test
    void concurrentRequestsCannotBypassRateLimit() throws Exception {
        RateLimitFilter.RateLimitProperties props = new RateLimitFilter.RateLimitProperties();
        props.setEnabled(true);
        props.setExecutePerMinute(5);

        RateLimitFilter filter = new RateLimitFilter(props);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            FilterChain chain = mock(FilterChain.class);
            AtomicInteger allowed = new AtomicInteger(0);
            AtomicInteger blocked = new AtomicInteger(0);

            List<Callable<Void>> tasks = new ArrayList<>();
            for (int i = 0; i < 15; i++) {
                tasks.add(() -> {
                    MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/execute");
                    req.setRemoteAddr("198.51.100.77");
                    MockHttpServletResponse res = new MockHttpServletResponse();
                    filter.doFilter(req, res, chain);
                    if (res.getStatus() == 200) {
                        allowed.incrementAndGet();
                    } else if (res.getStatus() == 429) {
                        blocked.incrementAndGet();
                    }
                    return null;
                });
            }
            List<Future<Void>> futures = pool.invokeAll(tasks);
            for (Future<Void> f : futures) {
                f.get();
            }

            assertThat(allowed.get()).isEqualTo(5);
            assertThat(blocked.get()).isEqualTo(10);
        } finally {
            pool.shutdownNow();
            filter.shutdown();
        }
    }

    @Test
    void handlesInvalidCidrMaskSafelyWithoutCrashing() {
        RateLimitFilter.RateLimitProperties props = new RateLimitFilter.RateLimitProperties();
        props.setTrustedProxies("10.0.0.0/99,invalid-ip");

        RateLimitFilter filter = new RateLimitFilter(props);
        try {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/languages");
            req.setRemoteAddr("10.0.0.5");
            req.addHeader("X-Forwarded-For", "203.0.113.10");
            assertThat(filter.resolveClientIp(req)).isEqualTo("10.0.0.5");
        } finally {
            filter.shutdown();
        }
    }

    @Test
    void bypassesInternalPathRateLimitOnlyInWorkerMode() throws Exception {
        RateLimitFilter.RateLimitProperties props = new RateLimitFilter.RateLimitProperties();
        props.setEnabled(true);
        props.setGeneralPerMinute(1);

        RateLimitFilter workerFilter = new RateLimitFilter(props, true);
        RateLimitFilter apiFilter = new RateLimitFilter(props, false);
        try {
            FilterChain chain = mock(FilterChain.class);
            for (int i = 0; i < 3; i++) {
                MockHttpServletRequest req = new MockHttpServletRequest("POST", "/internal/execute");
                req.setRemoteAddr("172.19.0.2");
                MockHttpServletResponse res = new MockHttpServletResponse();
                workerFilter.doFilter(req, res, chain);
                assertThat(res.getStatus()).isEqualTo(200);
            }

            MockHttpServletRequest apiReq1 = new MockHttpServletRequest("POST", "/internal/execute");
            apiReq1.setRemoteAddr("172.19.0.2");
            MockHttpServletResponse apiRes1 = new MockHttpServletResponse();
            apiFilter.doFilter(apiReq1, apiRes1, chain);
            assertThat(apiRes1.getStatus()).isEqualTo(200);

            MockHttpServletRequest apiReq2 = new MockHttpServletRequest("POST", "/internal/execute");
            apiReq2.setRemoteAddr("172.19.0.2");
            MockHttpServletResponse apiRes2 = new MockHttpServletResponse();
            apiFilter.doFilter(apiReq2, apiRes2, chain);
            assertThat(apiRes2.getStatus()).isEqualTo(429);
        } finally {
            workerFilter.shutdown();
            apiFilter.shutdown();
        }
    }
}

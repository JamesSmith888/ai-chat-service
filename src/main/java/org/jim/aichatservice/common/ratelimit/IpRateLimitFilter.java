package org.jim.aichatservice.common.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lightweight per-IP token-bucket rate limiter for unauthenticated, public
 * endpoints (currently the marketplace browse routes — see {@link #MATCHED_PREFIX}).
 *
 * <p><strong>Why a custom filter</strong>: the project intentionally avoids new
 * runtime dependencies for a single-instance deployment.  The bucket map is
 * bounded (see {@link #MAX_TRACKED_IPS}) and self-trims at write time when the
 * cap is reached, so memory usage is predictable.  For multi-instance / HA
 * deployments, replace this with bucket4j-redis or a gateway-level limiter.</p>
 *
 * <p><strong>IP extraction</strong> respects {@code TRUSTED_PROXY_COUNT} (number
 * of trusted reverse proxies in front of this service).  When set to {@code 0}
 * (the default) the filter ignores {@code X-Forwarded-For} entirely and uses the
 * direct peer address — preventing IP spoofing via header injection (OWASP A01).</p>
 *
 * <p>Authenticated endpoints are NOT rate-limited here; per-user quota is the
 * appropriate control surface for those (see {@code QuotaService}).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IpRateLimitFilter extends OncePerRequestFilter {

    /** Path prefixes that should be rate-limited.  Add new prefixes here when needed. */
    private static final String MATCHED_PREFIX = "/api/v1/marketplace/";

    /** Hard cap on the number of distinct IPs tracked simultaneously. */
    private static final int MAX_TRACKED_IPS = 50_000;

    /** Maximum requests allowed within the rolling {@link #WINDOW_NANOS} per IP. */
    @Value("${app.rate-limit.public-requests-per-minute:60}")
    private int maxRequestsPerMinute;

    /** Trusted reverse-proxy count: 0 disables X-Forwarded-For entirely (anti-spoof). */
    @Value("${app.rate-limit.trusted-proxy-count:0}")
    private int trustedProxyCount;

    private static final long WINDOW_NANOS = 60_000_000_000L; // 60s

    private final ObjectMapper objectMapper;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();
        if (path == null || !path.startsWith(MATCHED_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }
        // Don't double-limit authenticated users (they have their own quota).
        if (request.getHeader("Authorization") != null) {
            filterChain.doFilter(request, response);
            return;
        }
        // Admin endpoints are protected by SecurityConfig + role checks.
        if (path.startsWith("/api/v1/marketplace/admin/")) {
            filterChain.doFilter(request, response);
            return;
        }

        String ip = clientIp(request);
        Bucket bucket = buckets.computeIfAbsent(ip, k -> {
            // Lazy bound: when the map grows past the cap, evict the oldest 10%.
            // O(n) but only triggered on cap-hit; in steady state this is rare.
            if (buckets.size() >= MAX_TRACKED_IPS) {
                evictOldest();
            }
            return new Bucket();
        });

        if (!bucket.tryConsume(maxRequestsPerMinute)) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.setHeader("Retry-After", "60");
            objectMapper.writeValue(
                    response.getWriter(),
                    ApiResponse.error("Too many requests. Please retry after 60 seconds."));
            log.warn("rate-limit triggered ip={} path={}", ip, path);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private String clientIp(HttpServletRequest request) {
        if (trustedProxyCount > 0) {
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                String[] hops = xff.split(",");
                // The right-most `trustedProxyCount` entries are the trusted proxies;
                // the IP just to the left of them is the real client.
                int clientIndex = Math.max(0, hops.length - trustedProxyCount - 1);
                return hops[clientIndex].trim();
            }
        }
        return request.getRemoteAddr();
    }

    /** Remove the 10% oldest buckets to keep memory bounded. */
    private void evictOldest() {
        long cutoff = buckets.values().stream()
                .mapToLong(b -> b.lastSeenNanos.get())
                .sorted()
                .skip(Math.max(0, buckets.size() - MAX_TRACKED_IPS / 10))
                .findFirst()
                .orElse(Long.MAX_VALUE);
        Iterator<Map.Entry<String, Bucket>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().lastSeenNanos.get() < cutoff) {
                it.remove();
            }
        }
    }

    /** Per-IP sliding window: {@link #count} requests since {@link #windowStartNanos}. */
    private static final class Bucket {
        final AtomicLong windowStartNanos = new AtomicLong(System.nanoTime());
        final AtomicLong count = new AtomicLong(0);
        final AtomicLong lastSeenNanos = new AtomicLong(System.nanoTime());

        boolean tryConsume(int maxRequests) {
            long now = System.nanoTime();
            lastSeenNanos.set(now);
            long start = windowStartNanos.get();
            if (now - start > WINDOW_NANOS) {
                // Try to roll the window; CAS guards against concurrent rollers.
                if (windowStartNanos.compareAndSet(start, now)) {
                    count.set(0);
                }
            }
            return count.incrementAndGet() <= maxRequests;
        }
    }
}

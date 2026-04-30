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
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lightweight per-IP token-bucket rate limiter for unauthenticated, abuse-prone
 * endpoints.  Two independent scope groups are tracked:
 *
 * <ul>
 *   <li><strong>marketplace</strong> ({@link #MARKETPLACE_PREFIX}): browse routes
 *       limited at {@code app.rate-limit.public-requests-per-minute} (default 60/min).
 *       The {@code /admin/} sub-tree is excluded; an authenticated request short-
 *       circuits before the bucket is touched.</li>
 *   <li><strong>auth</strong> ({@link #AUTH_PREFIXES}): credential-handling routes
 *       (login / register / refresh / forgot-password) limited at
 *       {@code app.rate-limit.auth-requests-per-minute} (default 10/min).
 *       Authentication-header presence is <em>ignored</em> here \u2014 an attacker can
 *       trivially supply a junk Bearer token to bypass the marketplace short-
 *       circuit, and we still want to throttle credential brute-force.</li>
 * </ul>
 *
 * <p>Buckets are keyed by {@code "<scope>|<ip>"} so the two scopes never share
 * counters.  This means a marketplace-heavy session does not consume the auth
 * budget and vice versa.</p>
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
 * direct peer address \u2014 preventing IP spoofing via header injection (OWASP A01).</p>
 *
 * <p>Authenticated business endpoints other than the two scopes above are NOT
 * rate-limited here; per-user quota is the appropriate control surface for those
 * (see {@code QuotaService}).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IpRateLimitFilter extends OncePerRequestFilter {

    /** Marketplace browse routes (excludes {@code /admin/}). */
    private static final String MARKETPLACE_PREFIX = "/api/v1/marketplace/";

    /**
     * Credential-handling routes that are abuse-prone (brute-force / enumeration).
     * Adding a new path here should be paired with a {@code SecurityConfig}
     * permit-all entry; the filter is only effective for endpoints reachable
     * without prior authentication.
     */
    private static final Set<String> AUTH_PREFIXES = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/refresh",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password"
    );

    /** Hard cap on the number of distinct buckets tracked simultaneously. */
    private static final int MAX_TRACKED_IPS = 50_000;

    /** Maximum marketplace requests per minute per IP. */
    @Value("${app.rate-limit.public-requests-per-minute:60}")
    private int marketplaceMaxPerMinute;

    /**
     * Maximum auth requests per minute per IP.  Defaults to 10 \u2014 enough for a
     * legitimate user fat-fingering the password a few times, far below what's
     * needed to make credential stuffing economically viable.
     */
    @Value("${app.rate-limit.auth-requests-per-minute:10}")
    private int authMaxPerMinute;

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
        if (path == null) {
            filterChain.doFilter(request, response);
            return;
        }

        Scope scope = matchScope(path);
        if (scope == null) {
            filterChain.doFilter(request, response);
            return;
        }

        // Marketplace: skip if request is already authenticated (per-user quota
        // applies instead) and skip the admin sub-tree (role-protected).
        if (scope == Scope.MARKETPLACE) {
            if (request.getHeader("Authorization") != null) {
                filterChain.doFilter(request, response);
                return;
            }
            if (path.startsWith("/api/v1/marketplace/admin/")) {
                filterChain.doFilter(request, response);
                return;
            }
        }
        // Auth scope intentionally does NOT honour Authorization header \u2014 a
        // junk Bearer token must not unlock unlimited login attempts.

        String ip = clientIp(request);
        String key = scope.name() + "|" + ip;
        int limit = scope == Scope.AUTH ? authMaxPerMinute : marketplaceMaxPerMinute;

        Bucket bucket = buckets.computeIfAbsent(key, k -> {
            // Lazy bound: when the map grows past the cap, evict the oldest 10%.
            // O(n) but only triggered on cap-hit; in steady state this is rare.
            if (buckets.size() >= MAX_TRACKED_IPS) {
                evictOldest();
            }
            return new Bucket();
        });

        if (!bucket.tryConsume(limit)) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.setHeader("Retry-After", "60");
            objectMapper.writeValue(
                    response.getWriter(),
                    ApiResponse.error("Too many requests. Please retry after 60 seconds."));
            log.warn("rate-limit triggered scope={} ip={} path={}", scope, ip, path);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private Scope matchScope(String path) {
        if (path.startsWith(MARKETPLACE_PREFIX)) {
            return Scope.MARKETPLACE;
        }
        for (String prefix : AUTH_PREFIXES) {
            if (path.startsWith(prefix)) {
                return Scope.AUTH;
            }
        }
        return null;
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

    private enum Scope { MARKETPLACE, AUTH }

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

package org.jim.aichatservice.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.user.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Slf4j
@Service
public class TokenService {

    /**
     * Clock-skew tolerance applied to JWT expiration checks.
     *
     * <p>NTP-synchronised clocks typically drift by tens of milliseconds, but
     * mobile devices on poor networks (or with manually adjusted clocks) can be
     * seconds ahead or behind UTC.  Without leeway, a token whose expiration is
     * 0.5 s in the past for the server would be rejected even though the client
     * still considers it valid — surfacing as random forced logouts.
     *
     * <p>30 s aligns with industry practice (RFC 7519 §4.1.4 recommends a
     * "small leeway"; OpenID Connect Core §3.1.3.7 uses 5 min as an upper
     * bound).  It is short enough that an attacker cannot meaningfully reuse a
     * leaked-and-revoked token, but long enough to absorb realistic skew.
     */
    private static final Duration CLOCK_SKEW_LEEWAY = Duration.ofSeconds(30);

    private final SecretKey accessKey;
    private final SecretKey internalKey;
    private final long accessExpiryMinutes;
    private final long refreshExpiryDays;

    public TokenService(
            @Value("${jwt.secret}") String jwtSecret,
            @Value("${jwt.internal-secret}") String internalSecret,
            @Value("${jwt.access-expiry-minutes:15}") long accessExpiryMinutes,
            @Value("${jwt.refresh-expiry-days:7}") long refreshExpiryDays) {
        // HMAC-SHA256 requires at least 256 bits (32 bytes).  Failing fast at
        // startup prevents hard-to-diagnose auth errors at runtime.
        if (jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException(
                    "jwt.secret must be at least 32 bytes (256 bits) for HMAC-SHA256");
        }
        if (internalSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException(
                    "jwt.internal-secret must be at least 32 bytes (256 bits) for HMAC-SHA256");
        }
        this.accessKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.internalKey = Keys.hmacShaKeyFor(internalSecret.getBytes(StandardCharsets.UTF_8));
        this.accessExpiryMinutes = accessExpiryMinutes;
        this.refreshExpiryDays = refreshExpiryDays;
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(accessExpiryMinutes * 60);
        return Jwts.builder()
                .subject(user.getUsername())
                .claim("userId", user.getId())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(accessKey)
                .compact();
    }

    public String generateRefreshTokenValue() {
        return UUID.randomUUID().toString();
    }

    public String generateInternalServiceToken() {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(3600);
        return Jwts.builder()
                .subject("internal-service")
                .claim("service", "ai-chat-agent")
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(internalKey)
                .compact();
    }

    /**
     * Generates an internal JWT that includes the user's ID in the {@code "uid"} claim.
     *
     * <p>Used by Java → Python internal calls that must act on behalf of a specific user
     * (e.g. cache invalidation after a config update).  The Python endpoint validates the
     * signature and extracts the {@code uid} claim rather than trusting a forgeable
     * {@code X-User-Id} header (OWASP A01).
     *
     * @param userId the user whose identity should be embedded in the token
     * @return a signed JWT valid for 5 minutes
     */
    public String generateInternalTokenForUser(String userId) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(300); // 5 minutes — enough for one async call
        return Jwts.builder()
                .subject("internal-service")
                .claim("service", "ai-chat-agent")
                .claim("uid", userId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(internalKey)
                .compact();
    }

    public Instant refreshTokenExpiry() {
        return Instant.now().plusSeconds(refreshExpiryDays * 24 * 3600);
    }

    public String extractUsername(String token) {
        return parseClaims(token).getSubject();
    }

    public boolean isAccessTokenValid(String token) {
        try {
            Claims claims = parseClaims(token);
            // Reject only if the token expired more than CLOCK_SKEW_LEEWAY ago.
            // A token whose `exp` is up to 30 s in the past is still accepted to
            // tolerate client/server clock drift (NTP jitter, mobile clocks).
            Instant cutoff = Instant.now().minus(CLOCK_SKEW_LEEWAY);
            return !claims.getExpiration().toInstant().isBefore(cutoff);
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("JWT validation failed, reason={}", e.getMessage());
            return false;
        }
    }

    public boolean isInternalTokenValid(String token) {
        try {
            Jwts.parser()
                    .verifyWith(internalKey)
                    .clockSkewSeconds(CLOCK_SKEW_LEEWAY.toSeconds())
                    .build()
                    .parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Internal JWT validation failed, reason={}", e.getMessage());
            return false;
        }
    }

    /**
     * Extract the {@code "uid"} claim embedded by the Python agent when it issues
     * a per-user internal token.  Returns {@code null} if the claim is absent
     * (e.g. older tokens or service-level tokens without a user context).
     */
    public Long extractInternalUserId(String token) {
        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(internalKey)
                    .clockSkewSeconds(CLOCK_SKEW_LEEWAY.toSeconds())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Internal JWT signature validation failed (possible INTERNAL_JWT_SECRET mismatch), reason={}", e.getMessage());
            return null;
        }
        Object value = claims.get("uid");
        if (value instanceof Integer i) return i.longValue();
        if (value instanceof Long l) return l;
        if (value instanceof String s && !s.isBlank()) {
            try { return Long.parseLong(s); } catch (NumberFormatException ignored) {}
        }
        log.warn("Internal JWT validated but uid claim is absent or unparseable, value={}", value);
        return null;
    }

    public Long extractUserId(String token) {
        Object value = parseClaims(token).get("userId");
        if (value instanceof Integer i) return i.longValue();
        if (value instanceof Long l) return l;
        return null;
    }

    public String extractRole(String token) {
        return (String) parseClaims(token).get("role");
    }

    private Claims parseClaims(String token) {
        // Defence-in-depth: ``verifyWith(SecretKey)`` causes jjwt 0.12+ to
        // reject any token whose ``alg`` header does not match a HMAC family
        // member (HS256/HS384/HS512), so ``alg: none`` and asymmetric-key
        // forgeries are inherently rejected.  ``parseSignedClaims`` further
        // refuses unsigned JWTs.  ``clockSkewSeconds`` matches
        // ``isAccessTokenValid`` so the parser-level expiration check uses the
        // same leeway as our explicit check.
        return Jwts.parser()
                .verifyWith(accessKey)
                .clockSkewSeconds(CLOCK_SKEW_LEEWAY.toSeconds())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}

package org.jim.aichatservice.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByToken(String token);

    /**
     * Atomically consume a refresh token (Refresh Token Rotation, RFC 6819
     * §5.2.2.3).  Returns the number of rows updated:
     * <ul>
     *   <li>{@code 1} — caller is the legitimate consumer; proceed with rotation.</li>
     *   <li>{@code 0} — token does not exist, was already revoked by a
     *       concurrent {@code /auth/refresh} call, or expired between the
     *       initial lookup and the consume statement.  Caller MUST reject
     *       the request as if the token were invalid — do NOT issue a new
     *       access+refresh pair, otherwise two concurrent requests would
     *       both succeed and break rotation guarantees (and any
     *       reuse-detection downstream).</li>
     * </ul>
     *
     * <p>The single-statement {@code UPDATE … WHERE token = ? AND revoked = false}
     * is atomic at the row level under all PostgreSQL isolation modes (READ
     * COMMITTED and above) — no separate {@code SELECT … FOR UPDATE} +
     * application-side check is required, and there is no time-of-check vs.
     * time-of-act window.
     *
     * <p>Expiry is intentionally NOT folded into the WHERE clause: an expired
     * token should still be marked {@code revoked = true} on first sight so
     * that a subsequent reuse attempt is unambiguous in audit logs.  Callers
     * must check expiry themselves and reject after observing
     * {@code rows == 1}.
     */
    @Modifying
    @Query("UPDATE RefreshToken r SET r.revoked = true "
            + "WHERE r.token = :token AND r.revoked = false")
    int consumeIfActive(@Param("token") String token);

    @Modifying
    @Query("UPDATE RefreshToken r SET r.revoked = true WHERE r.user.id = :userId")
    void revokeAllByUserId(Long userId);

    /**
     * Physical cleanup of tokens that are no longer usable:
     * <ul>
     *   <li><b>expired</b> — past their {@code expires_at} timestamp</li>
     *   <li><b>revoked</b> — consumed during Refresh Token Rotation</li>
     * </ul>
     * Run periodically (e.g. daily) to keep the table bounded.  The rows
     * are truly dead: expired tokens can never be refreshed, and revoked
     * tokens have already been replaced by a new one.
     */
    @Modifying
    @Query("DELETE FROM RefreshToken r WHERE r.expiresAt < :threshold OR r.revoked = true")
    int deleteExpiredOrRevoked(@Param("threshold") Instant threshold);
}

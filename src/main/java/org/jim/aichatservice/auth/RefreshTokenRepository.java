package org.jim.aichatservice.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByToken(String token);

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

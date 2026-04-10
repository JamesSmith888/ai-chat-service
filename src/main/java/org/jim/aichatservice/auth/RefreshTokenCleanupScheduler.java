package org.jim.aichatservice.auth;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Nightly housekeeping for the {@code refresh_tokens} table.
 *
 * <p>With Refresh Token Rotation every refresh creates a new row; the spent
 * token is marked {@code revoked = true} but kept in the database until this
 * job removes it.  Additionally, tokens whose {@code expires_at} has passed
 * can never be used again.  This job removes both classes atomically so the
 * table stays bounded regardless of how long the application has been running.
 *
 * <p>Runs once per day at 03:00 UTC \u2014 well outside any peak traffic window.
 * The job is idempotent and safe to run multiple times.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshTokenCleanupScheduler {

    private final RefreshTokenRepository refreshTokenRepository;

    @Transactional(timeout = 30)
    @Scheduled(cron = "0 0 3 * * *")   // 03:00 UTC daily
    public void cleanup() {
        try {
            int deleted = refreshTokenRepository.deleteExpiredOrRevoked(Instant.now());
            if (deleted > 0) {
                log.info("refresh-token cleanup: removed {} expired/revoked rows", deleted);
            }
        } catch (Exception e) {
            // Log and swallow \u2014 a failed cleanup is not fatal; the next nightly
            // run will pick up any rows that were missed.
            log.warn("refresh-token cleanup failed, will retry tomorrow: {}", e.getMessage());
        }
    }
}

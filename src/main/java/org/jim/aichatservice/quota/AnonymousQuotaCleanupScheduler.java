package org.jim.aichatservice.quota;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Nightly TTL cleanup for the {@code anonymous_quotas} table.
 *
 * <p>Anonymous device quota records are created on every first message from a
 * new device UUID and are never explicitly deleted by the application.  Without
 * periodic pruning the table grows indefinitely (~36 M rows per year at modest
 * traffic), causing degraded query performance and unnecessary storage cost.
 *
 * <p>Records older than {@link #TTL_DAYS} days are safe to remove: they belong
 * to devices that have not been active within the retention window and whose
 * quota progress (even if non-zero) is stale enough to be irrelevant.  If such
 * a device returns it will receive a fresh zero-count record via the normal
 * getOrCreate path.</p>
 *
 * <p>Runs once per day at 02:30 UTC (offset from refresh_token cleanup at 03:00
 * to avoid competing for DB connections at the same time).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnonymousQuotaCleanupScheduler {

    /** Quota rows older than this are removed. */
    private static final int TTL_DAYS = 90;

    private final AnonymousQuotaRepository quotaRepository;

    @Transactional(timeout = 60)
    @Scheduled(cron = "0 30 2 * * *")   // 02:30 UTC daily
    public void cleanup() {
        Instant cutoff = Instant.now().minus(TTL_DAYS, ChronoUnit.DAYS);
        try {
            int deleted = quotaRepository.deleteOlderThan(cutoff);
            if (deleted > 0) {
                log.info("anonymous-quota cleanup: removed {} rows older than {} days", deleted, TTL_DAYS);
            }
        } catch (Exception e) {
            // Log and swallow — a failed cleanup is not fatal; the next nightly
            // run will pick up any rows that were missed.
            log.warn("anonymous-quota cleanup failed, will retry tomorrow: {}", e.getMessage());
        }
    }
}

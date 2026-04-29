package org.jim.aichatservice.quota;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface AnonymousQuotaRepository extends JpaRepository<AnonymousQuota, String> {

    /**
     * Atomically increment message_count and return the new value.
     * Uses a single DB round-trip to avoid the read-modify-write race present
     * in the ORM-level increment approach.
     *
     * <p>Inserts a new row if the device does not yet have a quota record
     * ({@code ON CONFLICT ... DO UPDATE}) so a separate {@code getOrCreate}
     * call is unnecessary.</p>
     */
    @Modifying
    @Query(value = """
            INSERT INTO anonymous_quotas (device_id, message_count, created_at, updated_at)
            VALUES (:deviceId, 1, NOW(), NOW())
            ON CONFLICT (device_id) DO UPDATE
                SET message_count = anonymous_quotas.message_count + 1,
                    updated_at    = NOW()
            """, nativeQuery = true)
    void atomicIncrement(@Param("deviceId") String deviceId);

    /**
     * Atomically reset message_count to 0 and return the value that was reset.
     * Called during quota transfer to avoid the read-modify-write race where a
     * concurrent {@code increment} call could be lost.
     *
     * <p>Returns the number of rows updated (0 = no record existed, 1 = reset).
     * Callers must query message_count separately if they need the pre-reset value;
     * see {@link QuotaService#transfer} for the two-step atomic pattern.</p>
     */
    @Modifying
    @Query(value = """
            UPDATE anonymous_quotas
            SET message_count = 0, updated_at = NOW()
            WHERE device_id = :deviceId AND message_count > 0
            """, nativeQuery = true)
    int atomicReset(@Param("deviceId") String deviceId);

    /**
     * Atomically read-and-reset message_count in a single transaction.
     *
     * <p>Used by {@link QuotaService#transfer} to avoid the read-modify-write
     * race against concurrent {@code atomicIncrement} calls. The pattern is:
     * <ol>
     *   <li>Acquire a row-level lock with {@code SELECT ... FOR UPDATE}
     *       — blocks any concurrent INSERT … ON CONFLICT DO UPDATE that
     *       targets the same {@code device_id} until this transaction commits.</li>
     *   <li>Caller reads the count from the returned entity.</li>
     *   <li>Caller invokes {@link #atomicReset(String)} (or this method again
     *       with a follow-up zeroing query) before commit.</li>
     * </ol>
     * Because the lock is held until commit, a concurrent {@code atomicIncrement}
     * either runs entirely before this read (already counted) or entirely after
     * the reset (counted toward the next billing cycle). No update can be lost.</p>
     */
    @Query(value = """
            SELECT message_count
            FROM anonymous_quotas
            WHERE device_id = :deviceId
            FOR UPDATE
            """, nativeQuery = true)
    Integer findCountForUpdate(@Param("deviceId") String deviceId);

    /**
     * Delete anonymous quota records older than the given cutoff.
     * Used by the nightly TTL cleanup to prevent unbounded table growth.
     * Returns the count of deleted rows.
     */
    @Modifying
    @Query(value = """
            DELETE FROM anonymous_quotas
            WHERE created_at < :cutoff
            """, nativeQuery = true)
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}

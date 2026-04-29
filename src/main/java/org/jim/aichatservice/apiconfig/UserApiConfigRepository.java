package org.jim.aichatservice.apiconfig;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserApiConfigRepository extends JpaRepository<UserApiConfig, UUID> {

    List<UserApiConfig> findAllByUserIdOrderByCreatedAtAsc(Long userId);

    Optional<UserApiConfig> findByIdAndUserId(UUID id, Long userId);

    Optional<UserApiConfig> findByUserIdAndActiveTrue(Long userId);

    /** Bulk-deactivate all configs for a user before activating the target. */
    @Modifying
    @Query("UPDATE UserApiConfig c SET c.active = false WHERE c.user.id = :userId")
    void deactivateAllByUserId(@Param("userId") Long userId);

    /**
     * Atomically activate exactly one config and deactivate all siblings in a single
     * UPDATE.  Replaces the legacy two-step (deactivateAll + setActive(true)) pattern
     * which had a TOCTOU window where a concurrent call could leave zero or two
     * configs marked active.  See AGENTS.md core constraint #9.
     */
    @Modifying
    @Query("""
            UPDATE UserApiConfig c
            SET c.active    = (c.id = :configId),
                c.updatedAt = :now
            WHERE c.user.id = :userId
              AND (c.active = true OR c.id = :configId)
            """)
    int atomicActivate(
            @Param("userId") Long userId,
            @Param("configId") UUID configId,
            @Param("now") java.time.Instant now);

    /** Flag the active config as needing an update (called by Python on auth failure). */
    @Modifying
    @Query("UPDATE UserApiConfig c SET c.needsUpdate = true WHERE c.user.id = :userId AND c.active = true")
    void flagActiveAsNeedsUpdate(@Param("userId") Long userId);
}

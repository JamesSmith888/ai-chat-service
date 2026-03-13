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

    Optional<UserApiConfig> findByUserIdAndProvider(Long userId, String provider);

    Optional<UserApiConfig> findByIdAndUserId(UUID id, Long userId);

    Optional<UserApiConfig> findByUserIdAndActiveTrue(Long userId);

    boolean existsByUserIdAndProvider(Long userId, String provider);

    /** Bulk-deactivate all configs for a user before activating the target. */
    @Modifying
    @Query("UPDATE UserApiConfig c SET c.active = false WHERE c.user.id = :userId")
    void deactivateAllByUserId(@Param("userId") Long userId);

    /** Flag the active config as needing an update (called by Python on auth failure). */
    @Modifying
    @Query("UPDATE UserApiConfig c SET c.needsUpdate = true WHERE c.user.id = :userId AND c.active = true")
    void flagActiveAsNeedsUpdate(@Param("userId") Long userId);
}

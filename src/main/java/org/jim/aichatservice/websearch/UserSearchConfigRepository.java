package org.jim.aichatservice.websearch;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSearchConfigRepository extends JpaRepository<UserSearchConfig, UUID> {

    List<UserSearchConfig> findAllByUserIdOrderByCreatedAtAsc(Long userId);

    Optional<UserSearchConfig> findByIdAndUserId(UUID id, Long userId);

    Optional<UserSearchConfig> findByUserIdAndActiveTrue(Long userId);

    Optional<UserSearchConfig> findByUserIdAndProvider(Long userId, String provider);

    /** Bulk-deactivate all configs for a user before activating the target. */
    @Modifying
    @Query("UPDATE UserSearchConfig c SET c.active = false WHERE c.user.id = :userId")
    void deactivateAllByUserId(@Param("userId") Long userId);
}

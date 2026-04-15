package org.jim.aichatservice.skills;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSkillRepository extends JpaRepository<UserSkill, UUID> {

    boolean existsByUserIdAndName(Long userId, String name);

    List<UserSkill> findAllByUserIdOrderByCreatedAtAsc(Long userId);

    List<UserSkill> findAllByUserIdAndEnabledTrueOrderByCreatedAtAsc(Long userId);

    Optional<UserSkill> findByIdAndUserId(UUID id, Long userId);

    Optional<UserSkill> findByUserIdAndName(Long userId, String name);

    /**
     * Atomically increment the activation counter and update the last-activated
     * timestamp. Uses a single UPDATE statement to avoid a read-modify-write
     * race condition under high concurrency (OWASP A09 — Insecure Design).
     */
    @Modifying
    @Query("""
            UPDATE UserSkill s
               SET s.activationCount  = s.activationCount + 1,
                   s.lastActivatedAt  = :now
             WHERE s.id = :id
            """)
    int incrementActivationCount(@Param("id") UUID id, @Param("now") Instant now);
}


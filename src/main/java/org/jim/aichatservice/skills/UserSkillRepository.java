package org.jim.aichatservice.skills;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSkillRepository extends JpaRepository<UserSkill, UUID> {

    boolean existsByUserIdAndName(Long userId, String name);

    List<UserSkill> findAllByUserIdOrderByCreatedAtAsc(Long userId);

    List<UserSkill> findAllByUserIdAndEnabledTrueOrderByCreatedAtAsc(Long userId);

    Optional<UserSkill> findByIdAndUserId(UUID id, Long userId);

    Optional<UserSkill> findByUserIdAndName(Long userId, String name);
}


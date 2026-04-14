package org.jim.aichatservice.skills;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSkillFileRepository extends JpaRepository<UserSkillFile, UUID> {

    List<UserSkillFile> findAllBySkillIdOrderByFilenameAsc(UUID skillId);

    Optional<UserSkillFile> findBySkillIdAndFilename(UUID skillId, String filename);

    boolean existsBySkillIdAndFilename(UUID skillId, String filename);

    void deleteAllBySkillId(UUID skillId);

    /**
     * Batch-load all files for a set of skill IDs in a single query.
     * Used by {@link UserSkillService} to avoid N+1 queries when listing skills.
     * Results are ordered by filename so callers receive a stable ordering.
     */
    @Query("SELECT f FROM UserSkillFile f WHERE f.skill.id IN :skillIds ORDER BY f.skill.id, f.filename ASC")
    List<UserSkillFile> findAllBySkillIdIn(@Param("skillIds") Collection<UUID> skillIds);
}

package org.jim.aichatservice.skills;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSkillFileRepository extends JpaRepository<UserSkillFile, UUID> {

    List<UserSkillFile> findAllBySkillIdOrderByFilenameAsc(UUID skillId);

    Optional<UserSkillFile> findBySkillIdAndFilename(UUID skillId, String filename);

    boolean existsBySkillIdAndFilename(UUID skillId, String filename);

    void deleteAllBySkillId(UUID skillId);
}

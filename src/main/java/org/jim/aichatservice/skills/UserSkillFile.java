package org.jim.aichatservice.skills;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * A single bundled file belonging to a user-defined Agent Skill.
 *
 * <p>Follows the Agent Skills specification (agentskills.io) Tier-3 model:
 * skills may bundle references/, scripts/, and assets/ alongside SKILL.md.
 * Each file is stored here with a relative path {@code filename} such as
 * {@code "references/api-reference.md"} or {@code "scripts/extract.py"}.
 *
 * <p>The relationship is {@code OneToMany} from {@link UserSkill}.
 * Deleting a skill cascades to all its files at the database level
 * ({@code ON DELETE CASCADE} in V16 migration).
 */
@Entity
@Table(
    name = "user_skill_files",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_skill_file",
        columnNames = {"skill_id", "filename"}
    )
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSkillFile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    /** Owning skill — lazy loaded; never null. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "skill_id", nullable = false, updatable = false)
    private UserSkill skill;

    /**
     * Relative path from skill root, e.g. {@code "references/api.md"}.
     * Max 255 characters.
     */
    @Column(name = "filename", nullable = false, length = 255, updatable = false)
    private String filename;

    /** File content (UTF-8 text). */
    @Setter
    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    @Builder.Default
    private String content = "";

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Setter
    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}

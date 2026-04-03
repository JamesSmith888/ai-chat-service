package org.jim.aichatservice.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Internal request (Python → Java) to fetch the content of a single skill file.
 *
 * <p>Two lookup modes are supported:
 * <ul>
 *   <li><b>By ID:</b> Provide {@code skillId} (UUID) + {@code filename}.</li>
 *   <li><b>By name:</b> Provide {@code userId} + {@code skillName} + {@code filename}.
 *       The service resolves the skill UUID internally.</li>
 * </ul>
 */
public record SkillFileInternalRequest(
        /** Skill UUID — provide for direct ID-based lookup. */
        UUID skillId,

        /** User numeric ID — provide for name-based lookup. */
        Long userId,

        /** Skill name — provide for name-based lookup. */
        String skillName,

        @NotBlank
        @Size(max = 255)
        String filename
) {}

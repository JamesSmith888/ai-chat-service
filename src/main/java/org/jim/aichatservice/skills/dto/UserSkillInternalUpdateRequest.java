package org.jim.aichatservice.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Internal update request used by the Python Agent.
 *
 * <p>Uses {@code name} (not UUID) as the identifier because the Agent only
 * knows skills by name.  The service resolves the skill internally via
 * {@code findByUserIdAndName}.</p>
 */
public record UserSkillInternalUpdateRequest(
        @NotBlank
        @Size(max = 64)
        String name,

        @Size(max = 1024)
        String description,

        String body
) {}

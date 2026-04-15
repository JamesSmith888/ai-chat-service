package org.jim.aichatservice.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for {@code POST /api/v1/skills/internal/activate}.
 *
 * <p>Sent by the Python agent as a fire-and-forget call after calling the
 * {@code activate_skill} tool so that the Java service can atomically
 * increment {@code activation_count} and update {@code last_activated_at}
 * on the matching {@code user_skills} row.</p>
 */
public record SkillActivateRequest(
        @NotBlank @Size(max = 64)
        String skillName
) {}

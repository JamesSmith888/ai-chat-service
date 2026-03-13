package org.jim.aichatservice.skills.dto;

import java.time.Instant;
import java.util.UUID;

public record UserSkillResponse(
        UUID id,
        String name,
        String description,
        String body,
        boolean enabled,
        Instant createdAt
) {}

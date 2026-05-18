package org.jim.aichatservice.skills.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record UserSkillResponse(
        UUID id,
        String name,
        String description,
        String body,
        boolean enabled,
        Instant createdAt,
        // Optional frontmatter fields (null when not set)
        String license,
        String compatibility,
        Map<String, Object> metadata,
        String allowedTools,
        // Bundled file metadata (content fetched separately via /skills/file/content)
        List<SkillFileResponse> files
) {}


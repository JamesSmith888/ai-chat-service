package org.jim.aichatservice.skills.dto;

import java.util.List;
import java.util.Map;

public record UserSkillInternalListResponse(
        List<UserSkillInternalItem> skills
) {
    /**
     * Minimal skill payload for the Python agent's internal endpoint.
     * Files contains only filenames (not content) — the agent loads content
     * on demand via the internal file endpoint for Tier-3 lazy loading.
     */
    public record UserSkillInternalItem(
            String name,
            String description,
            String body,
                        String compatibility,
                        Map<String, String> metadata,
            String allowedTools,
            List<String> files  // relative filenames, e.g. ["references/api.md"]
    ) {}
}


package org.jim.aichatservice.skills.dto;

import java.util.List;

public record UserSkillInternalListResponse(
        List<UserSkillInternalItem> skills
) {
    public record UserSkillInternalItem(
            String name,
            String description,
            String body
    ) {}
}

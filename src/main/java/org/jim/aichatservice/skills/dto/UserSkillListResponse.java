package org.jim.aichatservice.skills.dto;

import java.util.List;

public record UserSkillListResponse(
        List<UserSkillResponse> skills
) {}

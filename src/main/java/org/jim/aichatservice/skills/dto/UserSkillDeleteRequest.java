package org.jim.aichatservice.skills.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record UserSkillDeleteRequest(
        @NotNull
        UUID id
) {}

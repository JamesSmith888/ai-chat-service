package org.jim.aichatservice.skills.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record UserSkillToggleRequest(
        @NotNull
        UUID id,

        boolean enabled
) {}

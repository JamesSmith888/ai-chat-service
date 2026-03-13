package org.jim.aichatservice.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record UserSkillUpdateRequest(
        @NotNull
        UUID id,

        @NotBlank
        @Size(max = 1024)
        String description,

        String body
) {}

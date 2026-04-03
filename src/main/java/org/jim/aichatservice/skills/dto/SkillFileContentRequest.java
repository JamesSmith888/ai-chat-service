package org.jim.aichatservice.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Request to fetch the full content of a single bundled skill file. */
public record SkillFileContentRequest(
        @NotNull
        UUID skillId,

        @NotBlank
        @Size(max = 255)
        String filename
) {}

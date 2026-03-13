package org.jim.aichatservice.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserSkillCreateRequest(
        @NotBlank
        @Size(max = 64)
        @Pattern(regexp = "^[a-z][a-z0-9-]*$",
                 message = "Name must start with a lowercase letter and contain only lowercase letters, digits, and hyphens")
        String name,

        @NotBlank
        @Size(max = 1024)
        String description,

        String body
) {}

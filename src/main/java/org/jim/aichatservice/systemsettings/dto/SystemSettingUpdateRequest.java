package org.jim.aichatservice.systemsettings.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SystemSettingUpdateRequest(
        @NotBlank @Size(max = 64) String key,
        @NotBlank @Size(max = 512) String value
) {}

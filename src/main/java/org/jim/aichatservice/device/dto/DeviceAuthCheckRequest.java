package org.jim.aichatservice.device.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeviceAuthCheckRequest(
        @NotBlank @Size(max = 64) String deviceId
) {}

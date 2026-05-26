package org.jim.aichatservice.device.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeviceAuthGrantRequest(
        @NotBlank @Size(max = 64) String deviceId,
        @Size(max = 128) String deviceName,
        String grantType
) {}

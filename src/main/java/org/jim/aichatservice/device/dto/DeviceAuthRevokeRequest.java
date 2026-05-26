package org.jim.aichatservice.device.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record DeviceAuthRevokeRequest(
        @NotNull UUID authorizationId
) {}

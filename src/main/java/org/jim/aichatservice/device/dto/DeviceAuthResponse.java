package org.jim.aichatservice.device.dto;

import java.time.Instant;
import java.util.UUID;

public record DeviceAuthResponse(
        UUID id,
        Long ownerUserId,
        Long controllerUserId,
        String deviceId,
        String deviceName,
        String grantType,
        Instant expiresAt,
        Instant createdAt,
        boolean active
) {}

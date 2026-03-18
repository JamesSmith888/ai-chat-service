package org.jim.aichatservice.apiconfig.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * API config response returned to Flutter clients.
 * The API key is always masked — never returned as plaintext.
 */
public record UserApiConfigResponse(
        UUID id,
        String provider,
        String maskedApiKey,
        String model,
        String baseUrl,
        String displayName,
        boolean active,
        boolean needsUpdate,
        boolean supportsVision,
        Instant createdAt,
        Instant updatedAt
) {}

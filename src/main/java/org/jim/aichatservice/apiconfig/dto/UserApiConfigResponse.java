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
        /** Optional human-readable label set by the user (may be null). */
        String label,
        boolean active,
        boolean needsUpdate,
        boolean supportsVision,
        boolean enableThinking,
        String visionModel,
        Integer contextWindow,
        Instant createdAt,
        Instant updatedAt
) {}

package org.jim.aichatservice.websearch.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Public-facing response — API key is masked, never returned in plaintext.
 */
public record UserSearchConfigResponse(
        UUID id,
        String provider,
        String maskedApiKey,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {}

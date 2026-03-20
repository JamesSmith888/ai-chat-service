package org.jim.aichatservice.websearch.dto;

import java.util.UUID;

/**
 * Internal response returned to the Python agent — contains the PLAINTEXT API key.
 * Never exposed to Flutter clients.
 */
public record UserSearchConfigInternalResponse(
        UUID id,
        String provider,
        String apiKey   // plaintext — decrypted on the Java side
) {}

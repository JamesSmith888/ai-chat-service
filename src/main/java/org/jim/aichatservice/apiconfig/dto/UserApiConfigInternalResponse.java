package org.jim.aichatservice.apiconfig.dto;

/**
 * Internal response returned to the Python agent only.
 * Contains the DECRYPTED API key — only accessible via internal JWT.
 */
public record UserApiConfigInternalResponse(
        String provider,
        String apiKey,    // plaintext — internal use only
        String model,
        String baseUrl,
        boolean supportsVision
) {}

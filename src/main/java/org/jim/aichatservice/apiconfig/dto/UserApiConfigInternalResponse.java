package org.jim.aichatservice.apiconfig.dto;

import java.util.UUID;

/**
 * Internal response returned to the Python agent only.
 * Contains the DECRYPTED API key — only accessible via internal JWT.
 *
 * <p>The {@code id} field is included so Python can cache entries by config ID
 * (for per-conversation key selection) in addition to by user active-key.
 */
public record UserApiConfigInternalResponse(
        UUID id,
        String provider,
        String apiKey,    // plaintext — internal use only, never log
        String model,
        String baseUrl,
        boolean supportsVision,
        boolean enableThinking,
        String visionModel,
        Integer contextWindow
) {}

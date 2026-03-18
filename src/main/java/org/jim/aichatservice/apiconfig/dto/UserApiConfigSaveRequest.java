package org.jim.aichatservice.apiconfig.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request for saving (upsert) a user API config.
 * Provider is the natural key — saving to an existing provider replaces it.
 * apiKey is optional on update: when null or blank the existing encrypted key is kept.
 */
public record UserApiConfigSaveRequest(
        @NotBlank(message = "Provider is required")
        @Pattern(regexp = "^(deepseek|openai|anthropic|google|custom)$",
                 message = "Provider must be one of: deepseek, openai, anthropic, google, custom")
        String provider,

        // Nullable on update — null/blank means "keep existing key"
        @Size(min = 10, max = 500, message = "API key must be between 10 and 500 characters")
        String apiKey,

        @Size(max = 100, message = "Model name must be at most 100 characters")
        String model,

        @Size(max = 500, message = "Base URL must be at most 500 characters")
        String baseUrl,

        @Size(max = 100, message = "Display name must be at most 100 characters")
        String displayName,

        // Vision capability flag derived from the selected model.
        // When null the server retains the existing value (update path) or defaults to true (create path).
        Boolean supportsVision
) {}

package org.jim.aichatservice.websearch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request body for saving (upsert) a web search config.
 *
 * <p>If a config for the same provider already exists for this user it will
 * be updated with the new API key and set as active.  Otherwise a new record
 * is created and activated.
 */
public record UserSearchConfigSaveRequest(
        @NotBlank
        @Pattern(regexp = "^(tavily|brave|serper)$",
                 message = "provider must be one of: tavily, brave, serper")
        String provider,

        @NotBlank
        @Size(max = 500)
        String apiKey
) {}

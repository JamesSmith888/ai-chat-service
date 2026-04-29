package org.jim.aichatservice.preference.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for {@code POST /api/v1/preferences/set}.
 *
 * <p>Both fields are required and trimmed/lower-cased server-side; values
 * outside the per-key whitelist are rejected with HTTP 400.
 */
public record PreferenceSetRequest(
        @NotBlank
        @Size(max = 64)
        String key,

        @NotBlank
        @Size(max = 256)
        String value
) {
}

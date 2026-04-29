package org.jim.aichatservice.preference.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for {@code POST /api/v1/preferences/get}.
 */
public record PreferenceGetRequest(
        @NotBlank
        @Size(max = 64)
        String key
) {
}

package org.jim.aichatservice.preference.dto;

/**
 * Response payload for both {@code /get} and {@code /set} preference
 * endpoints.  {@code value} is {@code null} when the key has not been
 * set for the authenticated user (only for the {@code /get} path).
 */
public record PreferenceResponse(
        String key,
        String value
) {
}

package org.jim.aichatservice.apiconfig.dto;

/**
 * Internal request to flag the active API config as needing an update.
 * Called by the Python agent when it detects an authentication failure.
 */
public record UserApiConfigFlagRequest(
        // Body intentionally empty — user ID is provided via X-User-Id header.
) {}

package org.jim.aichatservice.apiconfig.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Internal request used by the Python agent to fetch a specific API config by
 * its UUID.  The config's ownership is validated server-side against
 * {@code X-User-Id} to prevent cross-user data leakage.
 */
public record UserApiConfigByIdRequest(
        @NotNull(message = "Config ID is required")
        UUID configId
) {}

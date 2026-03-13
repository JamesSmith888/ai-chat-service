package org.jim.aichatservice.apiconfig.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record UserApiConfigActivateRequest(
        @NotNull(message = "Config ID is required")
        UUID id
) {}

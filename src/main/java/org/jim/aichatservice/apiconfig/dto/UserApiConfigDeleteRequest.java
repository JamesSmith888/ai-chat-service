package org.jim.aichatservice.apiconfig.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record UserApiConfigDeleteRequest(
        @NotNull(message = "Config ID is required")
        UUID id
) {}

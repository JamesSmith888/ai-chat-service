package org.jim.aichatservice.websearch.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record UserSearchConfigActivateRequest(
        @NotNull UUID id
) {}

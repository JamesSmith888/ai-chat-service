package org.jim.aichatservice.notification.dto;

import jakarta.validation.constraints.NotNull;

public record ToggleSubscriptionRequest(@NotNull Long id, @NotNull Boolean enabled) {}

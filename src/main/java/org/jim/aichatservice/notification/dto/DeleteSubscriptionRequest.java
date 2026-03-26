package org.jim.aichatservice.notification.dto;

import jakarta.validation.constraints.NotNull;

public record DeleteSubscriptionRequest(@NotNull Long id) {}

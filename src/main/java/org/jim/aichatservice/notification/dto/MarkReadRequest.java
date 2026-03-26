package org.jim.aichatservice.notification.dto;

import jakarta.validation.constraints.NotNull;

/** id is received as a String from Flutter (notification IDs are serialised as strings). */
public record MarkReadRequest(@NotNull String id) {}

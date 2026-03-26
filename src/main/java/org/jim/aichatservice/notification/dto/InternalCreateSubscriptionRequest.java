package org.jim.aichatservice.notification.dto;

import jakarta.validation.constraints.*;

/**
 * Request body for the Python agent to create a subscription on behalf of a user.
 * Called from graph.py's create_subscription tool via the internal API.
 */
public record InternalCreateSubscriptionRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 2000) String prompt,
        @NotBlank @Pattern(regexp = "DAILY|WEEKLY") String frequency,
        @Min(0) @Max(23) int hourUtc,
        @Min(0) @Max(59) int minuteUtc,
        Short dayOfWeek
) {}

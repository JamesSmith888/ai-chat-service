package org.jim.aichatservice.notification.dto;

import java.time.Instant;

public record SubscriptionResponse(
        Long id,
        String name,
        String prompt,
        String frequency,
        Short dayOfWeek,
        int hourUtc,
        int minuteUtc,
        boolean enabled,
        Instant lastExecutedAt,
        Instant nextExecuteAt,
        Instant createdAt
) {}

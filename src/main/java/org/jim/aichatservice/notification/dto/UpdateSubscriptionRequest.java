package org.jim.aichatservice.notification.dto;

import jakarta.validation.constraints.*;

public record UpdateSubscriptionRequest(
        @NotNull Long id,
        @Size(max = 100) String name,
        @Size(max = 2000) String prompt,
        @Pattern(regexp = "DAILY|WEEKLY") String frequency,
        @Min(0) @Max(23) Integer hourUtc,
        @Min(0) @Max(59) Integer minuteUtc,
        Integer utcOffsetHours,
        Short dayOfWeek
) {}

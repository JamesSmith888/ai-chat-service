package org.jim.aichatservice.notification.dto;

import jakarta.validation.constraints.*;

public record CreateSubscriptionRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 2000) String prompt,
        /** "DAILY" or "WEEKLY" */
        @NotBlank @Pattern(regexp = "DAILY|WEEKLY") String frequency,
        /** 0-23 UTC */
        @Min(0) @Max(23) int hourUtc,
        /** 0-59 */
        @Min(0) @Max(59) int minuteUtc,
        /** User's UTC offset in hours (e.g. 8 for UTC+8). Used to display local time. */
        int utcOffsetHours,
        /** 0=Mon … 6=Sun; required when frequency = "WEEKLY". */
        Short dayOfWeek
) {}

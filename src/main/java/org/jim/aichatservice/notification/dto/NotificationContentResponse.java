package org.jim.aichatservice.notification.dto;

import java.time.Instant;
import java.util.List;

public record NotificationContentResponse(
        /** Serialised as String so Flutter (json_serializable) can cast directly. */
        String id,
        String subscriptionId,
        String subscriptionName,
        String title,
        /** First 200 chars of content for list cards. */
        String summary,
        /** Full content for detail view; empty string (never null) for list cards. */
        String content,
        List<CitationItem> citations,
        /** Named isRead so Jackson emits "isRead" — matches Flutter's @JsonKey default. */
        boolean isRead,
        Instant createdAt
) {
    public record CitationItem(String title, String url, String snippet) {}
}

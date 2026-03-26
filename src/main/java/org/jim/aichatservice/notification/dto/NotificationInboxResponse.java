package org.jim.aichatservice.notification.dto;

import java.util.List;

public record NotificationInboxResponse(
        List<NotificationContentResponse> items,
        long unreadCount,
        long totalCount,
        int pageNumber,
        int pageSize,
        int totalPages
) {}

package org.jim.aichatservice.conversation.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ConversationResponse(
        UUID id,
        String threadId,
        String title,
        String workspaceId,
        String source,
        Instant createdAt,
        Instant updatedAt,
        List<ConversationMessageResponse> messages
) {}
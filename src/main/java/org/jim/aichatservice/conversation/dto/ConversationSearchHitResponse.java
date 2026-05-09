package org.jim.aichatservice.conversation.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ConversationSearchHitResponse(
        UUID conversationId,
        String threadId,
        String title,
        String role,
        String snippet,
        Instant messageCreatedAt,
        Map<String, Object> metadata,
        List<Map<String, Object>> generatedImages,
        List<Map<String, Object>> citations,
        Map<String, Object> usageMetadata,
        Map<String, Object> planMetadata
) {}
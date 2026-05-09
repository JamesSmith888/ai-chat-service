package org.jim.aichatservice.conversation.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ConversationMessageResponse(
        UUID id,
        String clientMessageId,
        String role,
        String content,
        Instant createdAt,
        Map<String, Object> metadata,
        List<Map<String, Object>> toolCallsSummary,
        List<Map<String, Object>> generatedImages,
        List<Map<String, Object>> citations,
        Map<String, Object> usageMetadata,
        Map<String, Object> planMetadata
) {}
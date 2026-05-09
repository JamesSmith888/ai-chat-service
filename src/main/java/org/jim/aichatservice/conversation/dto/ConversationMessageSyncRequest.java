package org.jim.aichatservice.conversation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ConversationMessageSyncRequest(
        @NotBlank @Size(max = 128) String clientMessageId,
        @NotBlank @Pattern(regexp = "^(user|assistant|system)$") String role,
        @Size(max = 65536) String content,
        Instant createdAt,
        Map<String, Object> metadata,
        @Size(max = 32) List<Map<String, Object>> toolCallsSummary,
        @Size(max = 32) List<Map<String, Object>> generatedImages,
        @Size(max = 32) List<Map<String, Object>> citations,
        Map<String, Object> usageMetadata,
        Map<String, Object> planMetadata
) {}
package org.jim.aichatservice.conversation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.conversation.dto.*;
import org.jim.aichatservice.user.User;
import org.jim.aichatservice.user.UserRepository;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationService {

    private static final int DEFAULT_SEARCH_LIMIT = 5;
    private static final int DEFAULT_LIST_LIMIT = 30;
    private static final int MAX_JSON_TEXT_CHARS = 20_000;
    private static final int SNIPPET_CHARS = 240;
    private static final int PREVIEW_CHARS = 500;
    private static final int MAX_ARCHIVE_LIST_ITEMS = 32;
    private static final Set<String> MESSAGE_METADATA_KEYS = Set.of(
            "isSupplement",
            "supplementId",
            "supplementMode",
            "supplementAcknowledged",
            "supplementAutoSent");
    private static final Set<String> RESERVED_METADATA_PREFIXES = Set.of(
            "_",
            "skill_suggestion_",
            "lesson_");

    private final ConversationRepository conversationRepository;
    private final ConversationMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final ConversationArchiveProperties archiveProperties;

    @Transactional(timeout = 30)
    public ConversationResponse sync(Long userId, ConversationSyncRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BadRequestException("User not found"));
        conversationRepository.upsertByUserAndThread(
                userId,
                request.threadId(),
                cleanTitle(request.title()),
                cleanNullable(request.workspaceId()),
                cleanSource(request.source()));
        Conversation saved = conversationRepository.findByUserIdAndThreadId(userId, request.threadId())
                .orElseThrow(() -> new BadRequestException("Conversation sync failed"));

        List<ConversationMessageSyncRequest> messages = request.messages() == null
                ? List.of()
                : request.messages();
        for (ConversationMessageSyncRequest message : messages) {
            upsertMessage(user, saved, message);
        }
        log.info("conversation synced, userId={} threadId={} messages={}", userId, request.threadId(), messages.size());
        return toResponse(saved, true);
    }

    @Transactional(readOnly = true)
    public ConversationSearchResponse search(Long userId, ConversationSearchRequest request) {
        int limit = request.limit() == null ? DEFAULT_SEARCH_LIMIT : request.limit();
        String keyword = request.query().strip();
        List<ConversationMessage> messages = List.of();
        try {
            messages = messageRepository.findByFts(userId, keyword, limit);
        } catch (InvalidDataAccessResourceUsageException ex) {
            log.warn("conversation FTS unavailable, falling back to ILIKE, userId={}", userId);
        }
        if (messages.isEmpty()) {
            messages = messageRepository.findByKeywordFallback(userId, keyword, limit);
        }
        if (messages.isEmpty()) {
            messages = messageRepository.findRecentActive(userId, limit);
        }
        boolean includeImages = request.includeGeneratedImages() == null || request.includeGeneratedImages();
        List<ConversationSearchHitResponse> hits = messages.stream()
                .map(message -> toSearchHit(message, includeImages))
                .toList();
        return new ConversationSearchResponse(hits);
    }

    @Transactional(readOnly = true)
    public ConversationListResponse list(Long userId, ConversationListRequest request) {
        int limit = request.limit() == null ? DEFAULT_LIST_LIMIT : request.limit();
        List<ConversationResponse> conversations = conversationRepository.findRecentActive(userId, limit)
                .stream()
                .map(conversation -> toResponse(conversation, false))
                .toList();
        return new ConversationListResponse(conversations);
    }

    @Transactional(readOnly = true)
    public Optional<ConversationResponse> byThreadId(Long userId, ConversationThreadRequest request) {
        boolean includeMessages = request.includeMessages() == null || request.includeMessages();
        int messageLimit = resolveMessageLimit(request.messageLimit());
        return conversationRepository.findByUserIdAndThreadId(userId, request.threadId())
                .filter(conversation -> conversation.getDeletedAt() == null)
            .map(conversation -> toResponse(conversation, includeMessages, messageLimit));
    }

    @Transactional(timeout = 30)
    public ConversationOperationResponse delete(Long userId, ConversationDeleteRequest request) {
        conversationRepository.findByUserIdAndThreadId(userId, request.threadId())
                .ifPresent(conversation -> {
                    conversation.setDeletedAt(Instant.now());
                    conversation.setUpdatedAt(Instant.now());
                    conversationRepository.save(conversation);
                });
        return new ConversationOperationResponse(true, "Conversation deleted");
    }

    private void upsertMessage(User user, Conversation conversation, ConversationMessageSyncRequest request) {
        Map<String, Object> rawMetadata = sanitizeRawMap(request.metadata());
        Map<String, Object> metadata = sanitizeMessageMetadata(rawMetadata);
        List<Map<String, Object>> toolCalls = sanitizeList(request.toolCallsSummary());
        List<Map<String, Object>> generatedImages = sanitizeGeneratedImages(request.generatedImages());
        List<Map<String, Object>> citations = sanitizeCitations(firstNonNullList(
                request.citations(), listFromMetadata(rawMetadata, "citations")));
        Map<String, Object> usageMetadata = sanitizeUsageMetadata(firstNonNullMap(
                request.usageMetadata(), mapFromMetadata(rawMetadata, "usage")));
        Map<String, Object> planMetadata = sanitizePlanMetadata(firstNonNullMap(
                request.planMetadata(), planMetadataFromLegacy(rawMetadata)));
        messageRepository.upsertByUserConversationAndClientId(
                user.getId(),
                conversation.getId(),
                request.clientMessageId(),
                request.role(),
                request.content() == null ? "" : request.content(),
                request.createdAt() == null ? Instant.now() : request.createdAt(),
                writeJson(metadata),
                writeJson(toolCalls),
                writeJson(generatedImages),
                writeJson(citations),
                writeJson(usageMetadata),
                writeJson(planMetadata));
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new BadRequestException("Conversation metadata is invalid");
        }
    }

    private ConversationResponse toResponse(Conversation conversation, boolean includeMessages) {
        return toResponse(conversation, includeMessages, archiveProperties.messageWindowLimit());
    }

    private ConversationResponse toResponse(Conversation conversation, boolean includeMessages, int messageLimit) {
        List<ConversationMessageResponse> messages = includeMessages
                ? messageRepository.findRecentWindowByConversation(
                        conversation.getUser().getId(), conversation.getId(), messageLimit)
                    .stream().map(this::toMessageResponse).toList()
                : List.of();
        return new ConversationResponse(
                conversation.getId(),
                conversation.getThreadId(),
                conversation.getTitle(),
                conversation.getWorkspaceId(),
                conversation.getSource(),
                conversation.getCreatedAt(),
                conversation.getUpdatedAt(),
                messages
        );
    }

    private ConversationMessageResponse toMessageResponse(ConversationMessage message) {
        return new ConversationMessageResponse(
                message.getId(),
                message.getClientMessageId(),
                message.getRole(),
                message.getContent(),
                message.getCreatedAt(),
                message.getMetadata(),
                message.getToolCallsSummary(),
                sanitizeGeneratedImages(message.getGeneratedImages()),
                sanitizeCitations(message.getCitations()),
                sanitizeUsageMetadata(message.getUsageMetadata()),
                sanitizePlanMetadata(message.getPlanMetadata())
        );
    }

    private ConversationSearchHitResponse toSearchHit(ConversationMessage message, boolean includeImages) {
        Conversation conversation = message.getConversation();
        return new ConversationSearchHitResponse(
                conversation.getId(),
                conversation.getThreadId(),
                conversation.getTitle(),
                message.getRole(),
                snippet(message.getContent()),
                message.getCreatedAt(),
                searchMetadata(message.getMetadata()),
                includeImages ? sanitizeGeneratedImages(message.getGeneratedImages()) : List.of(),
                sanitizeCitations(message.getCitations()),
                sanitizeUsageMetadata(message.getUsageMetadata()),
                sanitizePlanMetadata(message.getPlanMetadata())
        );
    }

    static Map<String, Object> searchMetadata(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        copyIfPresent(metadata, out, "isSupplement");
        copyIfPresent(metadata, out, "supplementId");
        copyIfPresent(metadata, out, "supplementMode");
        copyIfPresent(metadata, out, "supplementAcknowledged");
        copyIfPresent(metadata, out, "supplementAutoSent");
        return out.isEmpty() ? Map.of() : Map.copyOf(out);
    }

    private static void copyIfPresent(Map<String, Object> source, Map<String, Object> target, String key) {
        Object value = source.get(key);
        if (value != null) {
            target.put(key, value);
        }
    }

    private int resolveMessageLimit(Integer requestedLimit) {
        int configuredLimit = archiveProperties.messageWindowLimit();
        if (requestedLimit == null) {
            return configuredLimit;
        }
        return Math.max(1, Math.min(requestedLimit, configuredLimit));
    }

    private static String cleanTitle(String title) {
        String stripped = title == null ? "Untitled" : title.strip();
        if (stripped.isBlank()) {
            return "Untitled";
        }
        return stripped.length() > 256 ? stripped.substring(0, 256) : stripped;
    }

    private static String cleanSource(String source) {
        String stripped = source == null ? "chat" : source.strip();
        if (stripped.isBlank()) {
            return "chat";
        }
        return stripped.length() > 50 ? stripped.substring(0, 50) : stripped;
    }

    private static String cleanNullable(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }

    private static String snippet(String content) {
        if (content == null || content.isBlank()) {
            return "";
        }
        String stripped = content.strip();
        return stripped.length() > SNIPPET_CHARS
                ? stripped.substring(0, SNIPPET_CHARS) + "..."
                : stripped;
    }

    private static Map<String, Object> sanitizeRawMap(Map<String, Object> input) {
        if (input == null || input.isEmpty()) {
            return Map.of();
        }
        if (input.toString().length() > MAX_JSON_TEXT_CHARS) {
            throw new BadRequestException("Conversation metadata is too large");
        }
        return Map.copyOf(input);
    }

    static Map<String, Object> sanitizeMessageMetadata(Map<String, Object> input) {
        if (input == null || input.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        for (String key : MESSAGE_METADATA_KEYS) {
            Object value = input.get(key);
            if (value != null) {
                out.put(key, compactValue(value));
            }
        }
        for (String key : input.keySet()) {
            for (String prefix : RESERVED_METADATA_PREFIXES) {
                if (key.startsWith(prefix)) {
                    log.warn("reserved conversation metadata key discarded, key={}", key);
                }
            }
        }
        return out.isEmpty() ? Map.of() : Map.copyOf(out);
    }

    static List<Map<String, Object>> sanitizeGeneratedImages(List<Map<String, Object>> input) {
        return sanitizeStructuredList(input, MAX_ARCHIVE_LIST_ITEMS, Map.of(
                "image_url", List.of("image_url", "imageUrl"),
                "prompt", List.of("prompt"),
                "model", List.of("model"),
                "aspect_ratio", List.of("aspect_ratio", "aspectRatio"),
                "cached", List.of("cached")));
    }

    static List<Map<String, Object>> sanitizeCitations(List<Map<String, Object>> input) {
        return sanitizeStructuredList(input, MAX_ARCHIVE_LIST_ITEMS, Map.of(
                "title", List.of("title"),
                "url", List.of("url"),
                "snippet", List.of("snippet"),
                "thumbnail_url", List.of("thumbnail_url", "thumbnailUrl")));
    }

    static Map<String, Object> sanitizeUsageMetadata(Map<String, Object> input) {
        if (input == null || input.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        copyCompact(input, out, "totalTokens", "totalTokens", "total_tokens");
        copyCompact(input, out, "requestTokens", "requestTokens", "request_tokens");
        copyCompact(input, out, "responseTokens", "responseTokens", "response_tokens");
        copyCompact(input, out, "contextWindow", "contextWindow", "context_window");
        return out.isEmpty() ? Map.of() : Map.copyOf(out);
    }

    static Map<String, Object> sanitizePlanMetadata(Map<String, Object> input) {
        if (input == null || input.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        copyCompact(input, out, "status", "status");
        copyCompact(input, out, "currentStepIndex", "currentStepIndex", "current_step_index");
        copyCompact(input, out, "totalSteps", "totalSteps", "total_steps");
        Object planSteps = input.get("planSteps");
        if (planSteps instanceof List<?> steps) {
            out.put("planSteps", steps.stream()
                    .filter(Map.class::isInstance)
                    .map(Map.class::cast)
                    .limit(12)
                    .map(ConversationService::sanitizePlanStep)
                    .filter(step -> !step.isEmpty())
                    .toList());
        }
        return out.isEmpty() ? Map.of() : Map.copyOf(out);
    }

    private static List<Map<String, Object>> sanitizeList(List<Map<String, Object>> input) {
        if (input == null || input.isEmpty()) {
            return List.of();
        }
        if (input.toString().length() > MAX_JSON_TEXT_CHARS) {
            throw new BadRequestException("Conversation metadata is too large");
        }
        return input.stream().map(Map::copyOf).toList();
    }

    private static List<Map<String, Object>> sanitizeStructuredList(
            List<Map<String, Object>> input,
            int maxItems,
            Map<String, List<String>> allowedKeys) {
        if (input == null || input.isEmpty()) {
            return List.of();
        }
        if (input.toString().length() > MAX_JSON_TEXT_CHARS) {
            throw new BadRequestException("Conversation metadata is too large");
        }
        return input.stream()
                .limit(maxItems)
                .map(item -> sanitizeStructuredMap(item, allowedKeys))
                .filter(item -> !item.isEmpty())
                .toList();
    }

    private static Map<String, Object> sanitizeStructuredMap(
            Map<?, ?> input,
            Map<String, List<String>> allowedKeys) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : allowedKeys.entrySet()) {
            for (String sourceKey : entry.getValue()) {
                Object value = input.get(sourceKey);
                if (value != null) {
                    out.put(entry.getKey(), compactValue(value));
                    break;
                }
            }
        }
        return out.isEmpty() ? Map.of() : Map.copyOf(out);
    }

    private static Map<String, Object> sanitizePlanStep(Map<?, ?> input) {
        return sanitizeStructuredMap(input, Map.of(
                "id", List.of("id"),
                "title", List.of("title"),
                "status", List.of("status"),
                "result", List.of("result"),
                "failure_reason", List.of("failure_reason", "failureReason")));
    }

    private static Object compactValue(Object value) {
        if (value instanceof String text) {
            return text.length() > PREVIEW_CHARS ? text.substring(0, PREVIEW_CHARS) + "..." : text;
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value;
        }
        return value.toString().length() > PREVIEW_CHARS
                ? value.toString().substring(0, PREVIEW_CHARS) + "..."
                : value.toString();
    }

        private static void copyCompact(
            Map<String, Object> input,
            Map<String, Object> output,
            String targetKey,
            String... sourceKeys) {
        for (String sourceKey : sourceKeys) {
            Object value = input.get(sourceKey);
            if (value != null) {
                output.put(targetKey, compactValue(value));
                return;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> listFromMetadata(Map<String, Object> metadata, String key) {
        Object value = metadata.get(key);
        if (!(value instanceof List<?> values)) {
            return List.of();
        }
        return values.stream()
                .filter(Map.class::isInstance)
                .map(item -> (Map<String, Object>) item)
                .toList();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapFromMetadata(Map<String, Object> metadata, String key) {
        Object value = metadata.get(key);
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private static Map<String, Object> planMetadataFromLegacy(Map<String, Object> metadata) {
        Map<String, Object> planMetadata = mapFromMetadata(metadata, "planMetadata");
        if (!planMetadata.isEmpty()) {
            return planMetadata;
        }
        List<Map<String, Object>> planSteps = listFromMetadata(metadata, "planSteps");
        return planSteps.isEmpty() ? Map.of() : Map.of("planSteps", planSteps);
    }

    private static List<Map<String, Object>> firstNonNullList(
            List<Map<String, Object>> primary,
            List<Map<String, Object>> fallback) {
        return primary != null ? primary : fallback;
    }

    private static Map<String, Object> firstNonNullMap(
            Map<String, Object> primary,
            Map<String, Object> fallback) {
        return primary != null ? primary : fallback;
    }
}
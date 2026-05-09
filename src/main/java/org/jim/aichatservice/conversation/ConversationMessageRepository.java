package org.jim.aichatservice.conversation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversationMessageRepository extends JpaRepository<ConversationMessage, UUID> {

    Optional<ConversationMessage> findByUserIdAndConversationIdAndClientMessageId(
            Long userId, UUID conversationId, String clientMessageId);

    @Query(value = """
            SELECT *
            FROM (
                SELECT m.*
                FROM conversation_messages m
                WHERE m.user_id = :userId
                  AND m.conversation_id = :conversationId
                ORDER BY m.created_at DESC
                LIMIT :limit
            ) recent
            ORDER BY recent.created_at ASC
            """, nativeQuery = true)
    List<ConversationMessage> findRecentWindowByConversation(
            @Param("userId") Long userId,
            @Param("conversationId") UUID conversationId,
            @Param("limit") int limit);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT INTO conversation_messages (
                conversation_id,
                user_id,
                client_message_id,
                role,
                content,
                created_at,
                metadata,
                tool_calls_summary,
                generated_images,
                citations,
                usage_metadata,
                plan_metadata
            )
            VALUES (
                :conversationId,
                :userId,
                :clientMessageId,
                :role,
                :content,
                :createdAt,
                CAST(:metadataJson AS jsonb),
                CAST(:toolCallsJson AS jsonb),
                CAST(:generatedImagesJson AS jsonb),
                CAST(:citationsJson AS jsonb),
                CAST(:usageMetadataJson AS jsonb),
                CAST(:planMetadataJson AS jsonb)
            )
            ON CONFLICT (user_id, conversation_id, client_message_id) DO UPDATE SET
                role = EXCLUDED.role,
                content = EXCLUDED.content,
                created_at = EXCLUDED.created_at,
                metadata = EXCLUDED.metadata,
                tool_calls_summary = EXCLUDED.tool_calls_summary,
                generated_images = EXCLUDED.generated_images,
                citations = EXCLUDED.citations,
                usage_metadata = EXCLUDED.usage_metadata,
                plan_metadata = EXCLUDED.plan_metadata
            """, nativeQuery = true)
    int upsertByUserConversationAndClientId(
            @Param("userId") Long userId,
            @Param("conversationId") UUID conversationId,
            @Param("clientMessageId") String clientMessageId,
            @Param("role") String role,
            @Param("content") String content,
            @Param("createdAt") java.time.Instant createdAt,
            @Param("metadataJson") String metadataJson,
            @Param("toolCallsJson") String toolCallsJson,
            @Param("generatedImagesJson") String generatedImagesJson,
            @Param("citationsJson") String citationsJson,
            @Param("usageMetadataJson") String usageMetadataJson,
            @Param("planMetadataJson") String planMetadataJson);

    @Query(value = """
            SELECT m.*
            FROM conversation_messages m
            JOIN conversations c ON c.id = m.conversation_id
            WHERE m.user_id = :userId
              AND c.deleted_at IS NULL
              AND m.search_vector IS NOT NULL
              AND m.search_vector @@ plainto_tsquery('simple', :keyword)
            ORDER BY ts_rank(m.search_vector, plainto_tsquery('simple', :keyword)) DESC,
                     m.created_at DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<ConversationMessage> findByFts(
            @Param("userId") Long userId,
            @Param("keyword") String keyword,
            @Param("limit") int limit);

    @Query(value = """
            SELECT m.*
            FROM conversation_messages m
            JOIN conversations c ON c.id = m.conversation_id
            WHERE m.user_id = :userId
              AND c.deleted_at IS NULL
              AND (
                                                  POSITION(LOWER(:keyword) IN LOWER(m.content)) > 0
                                          OR POSITION(LOWER(:keyword) IN LOWER(CAST(m.generated_images AS text))) > 0
                                          OR POSITION(LOWER(:keyword) IN LOWER(CAST(m.citations AS text))) > 0
                                          OR POSITION(LOWER(:keyword) IN LOWER(CAST(m.tool_calls_summary AS text))) > 0
                                          OR POSITION(LOWER(:keyword) IN LOWER(CAST(m.usage_metadata AS text))) > 0
                                          OR POSITION(LOWER(:keyword) IN LOWER(CAST(m.plan_metadata AS text))) > 0
                                          OR POSITION(LOWER(:keyword) IN LOWER(CAST(m.metadata AS text))) > 0
              )
            ORDER BY m.created_at DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<ConversationMessage> findByKeywordFallback(
            @Param("userId") Long userId,
            @Param("keyword") String keyword,
            @Param("limit") int limit);

    @Query(value = """
            SELECT m.*
            FROM conversation_messages m
            JOIN conversations c ON c.id = m.conversation_id
            WHERE m.user_id = :userId
              AND c.deleted_at IS NULL
            ORDER BY m.created_at DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<ConversationMessage> findRecentActive(@Param("userId") Long userId, @Param("limit") int limit);
}
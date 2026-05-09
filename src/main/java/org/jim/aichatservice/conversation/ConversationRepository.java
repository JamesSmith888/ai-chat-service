package org.jim.aichatservice.conversation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByUserIdAndThreadId(Long userId, String threadId);

    Optional<Conversation> findByUserIdAndId(Long userId, UUID id);

    List<Conversation> findByUserIdAndDeletedAtIsNullOrderByUpdatedAtDesc(Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT INTO conversations (user_id, thread_id, title, workspace_id, source, created_at, updated_at, deleted_at)
            VALUES (:userId, :threadId, :title, :workspaceId, :source, NOW(), NOW(), NULL)
            ON CONFLICT (user_id, thread_id) DO UPDATE SET
                title = EXCLUDED.title,
                workspace_id = EXCLUDED.workspace_id,
                source = EXCLUDED.source,
                updated_at = EXCLUDED.updated_at,
                deleted_at = NULL
            """, nativeQuery = true)
    int upsertByUserAndThread(
            @Param("userId") Long userId,
            @Param("threadId") String threadId,
            @Param("title") String title,
            @Param("workspaceId") String workspaceId,
            @Param("source") String source);

    @Query(value = """
            SELECT c.*
            FROM conversations c
            WHERE c.user_id = :userId
              AND c.deleted_at IS NULL
            ORDER BY c.updated_at DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<Conversation> findRecentActive(@Param("userId") Long userId, @Param("limit") int limit);
}
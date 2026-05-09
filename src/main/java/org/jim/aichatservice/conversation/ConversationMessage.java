package org.jim.aichatservice.conversation;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jim.aichatservice.user.User;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(
        name = "conversation_messages",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "conversation_id", "client_message_id"})
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversationMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false, updatable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "client_message_id", nullable = false, length = 128, updatable = false)
    private String clientMessageId;

    @Setter
    @Column(name = "role", nullable = false, length = 20)
    private String role;

    @Setter
    @Column(name = "content", nullable = false, columnDefinition = "text")
    @Builder.Default
    private String content = "";

    @Setter
    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Setter
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private Map<String, Object> metadata = Map.of();

    @Setter
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tool_calls_summary", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<Map<String, Object>> toolCallsSummary = List.of();

    @Setter
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "generated_images", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<Map<String, Object>> generatedImages = List.of();

    @Setter
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "citations", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private List<Map<String, Object>> citations = List.of();

    @Setter
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "usage_metadata", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private Map<String, Object> usageMetadata = Map.of();

    @Setter
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "plan_metadata", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private Map<String, Object> planMetadata = Map.of();
}
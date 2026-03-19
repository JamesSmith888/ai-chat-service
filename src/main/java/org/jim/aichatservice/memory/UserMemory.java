package org.jim.aichatservice.memory;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jim.aichatservice.user.User;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Entity representing a single long-term memory entry for a user.
 *
 * <p>Memories are scoped to a (user_id, memory_type, namespace, mem_key) tuple.
 * The {@code value} JSONB column stores the actual content; schema varies by type.
 * The {@code embedding} column holds a float8[] vector for semantic search (nullable).</p>
 *
 * <p>Memory types:
 * <ul>
 *   <li>{@code profile}    – singleton user profile (namespace="main", key="main")</li>
 *   <li>{@code note}       – collection of knowledge notes (key=uuid)</li>
 *   <li>{@code episodic}   – collection of past experiences (key=uuid)</li>
 *   <li>{@code procedural} – learned behavioural instructions (namespace="main", key="instructions")</li>
 *   <li>{@code summary}    – conversation summary (namespace=thread_id, key="summary")</li>
 * </ul>
 * </p>
 */
@Entity
@Table(
    name = "user_memories",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "memory_type", "namespace", "mem_key"})
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserMemory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "memory_type", nullable = false, length = 50, updatable = false)
    private String memoryType;

    @Setter
    @Column(name = "namespace", nullable = false, length = 255)
    @Builder.Default
    private String namespace = "main";

    @Column(name = "mem_key", nullable = false, length = 255, updatable = false)
    private String memKey;

    /**
     * JSON document holding the memory content.
     * Mapped as JSONB using Hibernate's native JSON type support.
     */
    @Setter
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "value", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> value;

    /**
     * Float8 array embedding for semantic similarity search.
     * Null when the user's LLM provider does not support embedding APIs.
     */
    @Setter
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "embedding", columnDefinition = "float8[]")
    private double[] embedding;

    /**
     * Dimension of the embedding vector (e.g. 1536 for OpenAI text-embedding-3-small).
     * Used to filter out mismatched embeddings during cross-provider migrations.
     */
    @Setter
    @Column(name = "embedding_dims")
    private Integer embeddingDims;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Setter
    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}

package org.jim.aichatservice.conversation;

import jakarta.persistence.*;
import lombok.*;
import org.jim.aichatservice.user.User;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "conversations",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "thread_id"})
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "thread_id", nullable = false, length = 64, updatable = false)
    private String threadId;

    @Setter
    @Column(name = "title", nullable = false, length = 256)
    private String title;

    @Setter
    @Column(name = "workspace_id", length = 128)
    private String workspaceId;

    @Setter
    @Column(name = "source", nullable = false, length = 50)
    @Builder.Default
    private String source = "chat";

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Setter
    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();

    @Setter
    @Column(name = "deleted_at")
    private Instant deletedAt;
}
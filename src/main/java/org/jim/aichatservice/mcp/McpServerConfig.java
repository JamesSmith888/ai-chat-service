package org.jim.aichatservice.mcp;

import jakarta.persistence.*;
import lombok.*;
import org.jim.aichatservice.user.User;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "mcp_server_configs",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "name"})
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class McpServerConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Setter
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Setter
    @Column(name = "url", nullable = false, length = 500)
    private String url;

    @Setter
    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;

    /**
     * When {@code true}, the AI agent must call {@code request_authorization}
     * and receive explicit user approval before using any tool from this
     * server.  Defaults to {@code false} (tools execute immediately).
     */
    @Setter
    @Column(name = "requires_auth", nullable = false, columnDefinition = "boolean default false")
    @Builder.Default
    private boolean requiresAuth = false;

    /**
     * AES-256-GCM encrypted JSON blob of custom HTTP headers to send with
     * every request to this MCP server.  Typical use: Bearer tokens, API keys.
     * {@code null} means no custom headers.  Decrypted by
     * {@link McpHeadersCrypto} before being forwarded to the Python agent.
     */
    @Setter
    @Column(name = "headers_encrypted")
    private byte[] headersEncrypted;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Setter
    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}

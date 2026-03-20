package org.jim.aichatservice.websearch;

import jakarta.persistence.*;
import lombok.*;
import org.jim.aichatservice.user.User;

import java.time.Instant;
import java.util.UUID;

/**
 * JPA entity for a user's web search provider API key configuration.
 *
 * <p>The API key is stored AES-256-GCM encrypted via
 * {@link org.jim.aichatservice.apiconfig.crypto.ApiKeyEncryptor}.
 *
 * <p>At most one config per user can be {@code active = true} at any given
 * time.  This invariant is enforced in {@link UserSearchConfigService}.
 * When no config is active the Python agent falls back to the server-side
 * default provider (or DuckDuckGo for free).
 */
@Entity
@Table(
    name = "user_search_configs",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_user_search_provider",
        columnNames = {"user_id", "provider"}
    )
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSearchConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    /** Provider identifier: tavily | brave | serper */
    @Column(name = "provider", nullable = false, length = 50, updatable = false)
    private String provider;

    /** AES-256-GCM encrypted API key, Base64-encoded. Never returned in plaintext to the client. */
    @Setter
    @Column(name = "encrypted_api_key", nullable = false, columnDefinition = "TEXT")
    private String encryptedApiKey;

    /** Whether this is the currently active search config for the user. */
    @Setter
    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Setter
    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}

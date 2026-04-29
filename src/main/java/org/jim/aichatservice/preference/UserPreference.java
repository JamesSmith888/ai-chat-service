package org.jim.aichatservice.preference;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/**
 * Per-user key/value preference store.
 *
 * <p>Schema is intentionally generic ({@code (user_id, pref_key) → pref_value})
 * so future small per-user knobs can be added without further migrations.
 *
 * <p>The composite primary key {@link UserPreferenceId} provides atomic
 * uniqueness on {@code (user_id, key)} which the repository UPSERT path
 * relies on (constraint #9 in {@code ai-chat-service/AGENTS.md}).
 *
 * <p>Values are short, non-sensitive strings.  Anything secret belongs in
 * {@code user_api_configs} where it is AES-256-GCM encrypted.
 */
@Entity
@Table(name = "user_preferences")
@IdClass(UserPreference.UserPreferenceId.class)
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserPreference {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Id
    @Column(name = "pref_key", nullable = false, updatable = false, length = 64)
    private String prefKey;

    @Setter
    @Column(name = "pref_value", nullable = false, length = 256)
    private String prefValue;

    @Setter
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }

    /**
     * Composite primary-key class as required by JPA's {@code @IdClass}.
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserPreferenceId implements Serializable {
        private Long userId;
        private String prefKey;
    }
}

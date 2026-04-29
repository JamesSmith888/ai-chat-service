package org.jim.aichatservice.modelcatalog;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * JPA entity for the {@code model_catalog} dictionary table (Flyway V30).
 *
 * <p>Holds <b>L3</b> default context-window data for known models, indexed by
 * {@code (provider, pattern)}.  This table replaces the runtime role of the
 * Python-side {@code app/llm/context_windows.py::_TABLE} keyword inference;
 * the Python {@code _TABLE} is retained as an offline bootstrap fallback only.
 *
 * <p>The {@link org.jim.aichatservice.apiconfig.UserApiConfig#contextWindow}
 * column (L1 user override) is orthogonal and unaffected by this table.
 *
 * <p>See ai-chat-service/AGENTS.md「模型字典」 and ai-chat-agent约束 #57.
 */
@Entity
@Table(name = "model_catalog")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ModelCatalogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "provider", nullable = false, length = 64)
    private String provider;

    @Column(name = "pattern", nullable = false, length = 255)
    private String pattern;

    /** {@code prefix | regex | exact} — see CHECK constraint in V30. */
    @Column(name = "pattern_type", nullable = false, length = 16)
    private String patternType;

    @Setter
    @Column(name = "context_window", nullable = false)
    private Integer contextWindow;

    /** {@code official_doc | community_inferred | user_reported}. */
    @Setter
    @Column(name = "source", nullable = false, length = 32)
    private String source;

    /** Smaller numbers match first; default 100 (prefix) / 200 (regex) / 50 (exact). */
    @Setter
    @Column(name = "priority", nullable = false)
    private Integer priority;

    @Setter
    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Setter
    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Setter
    @Column(name = "updated_by", length = 128)
    private String updatedBy;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (priority == null) priority = "regex".equals(patternType) ? 200 : "exact".equals(patternType) ? 50 : 100;
        if (source == null) source = "official_doc";
        if (patternType == null) patternType = "prefix";
    }
}

package org.jim.aichatservice.skills;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jim.aichatservice.user.User;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(
    name = "user_skills",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "name"})
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSkill {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "name", nullable = false, length = 64)
    private String name;

    @Setter
    @Column(name = "description", nullable = false, length = 1024)
    private String description;

    @Setter
    @Column(name = "body", nullable = false, columnDefinition = "TEXT")
    @Builder.Default
    private String body = "";

    @Setter
    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;

    // ── Agent Skills spec optional frontmatter fields ────────────────────────

    /** License name or path to bundled license file (optional, ≤255 chars). */
    @Setter
    @Column(name = "license", length = 255)
    private String license;

    /**
     * Environment requirements: intended product, system packages, network
     * access, etc. (optional, ≤500 chars per the spec).
     */
    @Setter
    @Column(name = "compatibility", length = 500)
    private String compatibility;

    /**
     * Arbitrary metadata (optional).  Stored as JSONB to allow flexible
     * extension without schema migrations.  Values may be strings, lists,
     * or nested maps (e.g. {@code requiredEnv: ["TOKEN_A"]},
     * {@code httpAuth: {"type": "bearer", "env": "MY_TOKEN"}}).
     */
    @Setter
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", columnDefinition = "jsonb")
    private Map<String, Object> metadata;

    /**
     * Space-delimited list of pre-approved tools the skill may use
     * (experimental per the spec).  Example: {@code "Bash(git:*) Read"}.
     */
    @Setter
    @Column(name = "allowed_tools", columnDefinition = "TEXT")
    private String allowedTools;

    /** Total number of times this skill has been activated by the agent. */
    @Setter
    @Column(name = "activation_count", nullable = false, columnDefinition = "integer default 0")
    @Builder.Default
    private int activationCount = 0;

    /** Timestamp of the most recent activation (null = never activated). */
    @Setter
    @Column(name = "last_activated_at")
    private Instant lastActivatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Setter
    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}

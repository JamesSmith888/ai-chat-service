package org.jim.aichatservice.marketplace;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "marketplace_items",
    uniqueConstraints = @UniqueConstraint(columnNames = {"item_type", "name"})
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarketplaceItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    /** "MCP" or "SKILL". */
    @Column(name = "item_type", nullable = false, length = 10)
    private String itemType;

    /** Unique slug-like name within the item_type, e.g. "brave-search". */
    @Setter
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Setter
    @Column(name = "display_name", nullable = false, length = 200)
    private String displayName;

    /** One-line description for card display. */
    @Setter
    @Column(name = "short_description", nullable = false, length = 300)
    @Builder.Default
    private String shortDescription = "";

    /** Full Markdown description for the detail page. */
    @Setter
    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    @Builder.Default
    private String description = "";

    @Setter
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private MarketplaceCategory category;

    @Setter
    @Column(name = "author", nullable = false, length = 100)
    @Builder.Default
    private String author = "";

    /** Material icon name used in the UI, e.g. "extension". */
    @Setter
    @Column(name = "icon_name", nullable = false, length = 100)
    @Builder.Default
    private String iconName = "extension";

    // ── MCP-specific ──────────────────────────────────────────────────────

    @Setter
    @Column(name = "server_url", length = 500)
    private String serverUrl;

    @Setter
    @Column(name = "requires_auth", nullable = false)
    @Builder.Default
    private boolean requiresAuth = false;

    // ── Skill-specific ────────────────────────────────────────────────────

    @Setter
    @Column(name = "skill_body", nullable = false, columnDefinition = "TEXT")
    @Builder.Default
    private String skillBody = "";

    // ── Discovery ─────────────────────────────────────────────────────────

    /** Comma-separated tag list, e.g. "search,web,productivity". */
    @Setter
    @Column(name = "tags", nullable = false, length = 500)
    @Builder.Default
    private String tags = "";

    @Setter
    @Column(name = "featured", nullable = false)
    @Builder.Default
    private boolean featured = false;

    /** When true, this skill is bundled with ai-chat-agent and active for all users without installation. */
    @Setter
    @Column(name = "is_builtin", nullable = false)
    @Builder.Default
    private boolean isBuiltin = false;

    /** "active", "inactive", or "deprecated". */
    @Setter
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "active";

    // ── Counters (denormalised) ───────────────────────────────────────────

    @Setter
    @Column(name = "install_count", nullable = false)
    @Builder.Default
    private long installCount = 0;

    @Setter
    @Column(name = "rating_sum", nullable = false)
    @Builder.Default
    private long ratingSum = 0;

    @Setter
    @Column(name = "rating_count", nullable = false)
    @Builder.Default
    private long ratingCount = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Setter
    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();

    /** Computed average rating; returns 0 when no ratings exist yet. */
    public double getAverageRating() {
        return ratingCount == 0 ? 0.0 : (double) ratingSum / ratingCount;
    }
}

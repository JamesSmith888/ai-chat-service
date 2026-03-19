package org.jim.aichatservice.marketplace;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "marketplace_categories",
    uniqueConstraints = @UniqueConstraint(columnNames = {"item_type", "slug"})
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarketplaceCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    /** "MCP" or "SKILL". */
    @Column(name = "item_type", nullable = false, length = 10)
    private String itemType;

    /** URL-safe slug, e.g. "search-web". */
    @Column(name = "slug", nullable = false, length = 50)
    private String slug;

    @Setter
    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    @Setter
    @Column(name = "description", length = 500)
    private String description;

    /** Material icon name, e.g. "search". */
    @Setter
    @Column(name = "icon", nullable = false, length = 100)
    @Builder.Default
    private String icon = "extension";

    @Setter
    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private int sortOrder = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}

package org.jim.aichatservice.marketplace;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "marketplace_registries")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarketplaceRegistry {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Setter
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Setter
    @Column(name = "description", length = 500)
    private String description;

    @Setter
    @Column(name = "url", nullable = false, length = 500)
    private String url;

    @Setter
    @Column(name = "icon_url", length = 500)
    private String iconUrl;

    /** "MCP", "SKILL", or "BOTH". */
    @Setter
    @Column(name = "registry_type", nullable = false, length = 10)
    @Builder.Default
    private String registryType = "BOTH";

    @Setter
    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private int sortOrder = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}

package org.jim.aichatservice.modelcatalog.dto;

import org.jim.aichatservice.modelcatalog.ModelCatalogEntry;

import java.time.Instant;

/** User/admin-facing entry view (read-only fields). */
public record ModelCatalogEntryResponse(
        Long    id,
        String  provider,
        String  pattern,
        String  patternType,
        Integer contextWindow,
        String  source,
        Integer priority,
        String  notes,
        boolean enabled,
        Instant updatedAt,
        String  updatedBy
) {
    public static ModelCatalogEntryResponse from(ModelCatalogEntry e) {
        return new ModelCatalogEntryResponse(
                e.getId(),
                e.getProvider(),
                e.getPattern(),
                e.getPatternType(),
                e.getContextWindow(),
                e.getSource(),
                e.getPriority(),
                e.getNotes(),
                e.isEnabled(),
                e.getUpdatedAt(),
                e.getUpdatedBy()
        );
    }
}

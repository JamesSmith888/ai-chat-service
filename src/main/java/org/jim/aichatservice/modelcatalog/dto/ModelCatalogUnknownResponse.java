package org.jim.aichatservice.modelcatalog.dto;

import org.jim.aichatservice.modelcatalog.ModelCatalogUnknown;

import java.time.Instant;

public record ModelCatalogUnknownResponse(
        String  provider,
        String  model,
        Long    observationCount,
        Instant firstSeen,
        Instant lastSeen
) {
    public static ModelCatalogUnknownResponse from(ModelCatalogUnknown u) {
        return new ModelCatalogUnknownResponse(
                u.getProvider(), u.getModel(), u.getObservationCount(),
                u.getFirstSeen(), u.getLastSeen());
    }
}

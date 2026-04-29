package org.jim.aichatservice.modelcatalog.dto;

/**
 * Resolution result returned to internal callers.  All fields may be null when
 * the (provider, model) was not found — caller should then mark the model's
 * context window as {@code unknown}.
 */
public record ModelCatalogResolveResponse(
        Integer contextWindow,
        String  source,
        String  matchedPattern,
        String  matchedPatternType
) {
    public static ModelCatalogResolveResponse miss() {
        return new ModelCatalogResolveResponse(null, null, null, null);
    }
}

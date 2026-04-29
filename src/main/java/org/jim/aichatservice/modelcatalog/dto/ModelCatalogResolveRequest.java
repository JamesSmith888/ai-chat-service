package org.jim.aichatservice.modelcatalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Internal request: resolve (provider, model) → context window. */
public record ModelCatalogResolveRequest(
        @NotBlank @Size(max = 64)  String provider,
        @NotBlank @Size(max = 255) String model
) {}

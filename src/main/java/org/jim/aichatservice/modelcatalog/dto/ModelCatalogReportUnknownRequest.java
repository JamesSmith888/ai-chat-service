package org.jim.aichatservice.modelcatalog.dto;

import jakarta.validation.constraints.*;

/**
 * Internal report from the Python agent: a runtime (provider, model) pair
 * resolved as {@code unknown}.  Atomic upsert in the service layer.
 */
public record ModelCatalogReportUnknownRequest(
        @NotBlank @Size(max = 64)  String provider,
        @NotBlank @Size(max = 255) String model
) {}

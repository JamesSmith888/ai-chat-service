package org.jim.aichatservice.marketplace.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record MarketplaceRateRequest(
        @NotNull UUID itemId,
        @Min(1) @Max(5) int rating
) {}

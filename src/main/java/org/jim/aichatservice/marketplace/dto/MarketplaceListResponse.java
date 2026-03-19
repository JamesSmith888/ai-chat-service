package org.jim.aichatservice.marketplace.dto;

import java.util.List;

public record MarketplaceListResponse(
        List<MarketplaceItemSummary> items,
        long totalCount,
        int page,
        int totalPages
) {}

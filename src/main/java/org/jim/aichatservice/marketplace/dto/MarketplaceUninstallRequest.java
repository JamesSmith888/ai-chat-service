package org.jim.aichatservice.marketplace.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record MarketplaceUninstallRequest(@NotNull UUID itemId) {}

package org.jim.aichatservice.quota.dto;

import jakarta.validation.constraints.NotBlank;

public record QuotaTransferRequest(@NotBlank String deviceId) {}

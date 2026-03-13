package org.jim.aichatservice.quota.dto;

import jakarta.validation.constraints.NotBlank;

public record QuotaGetRequest(@NotBlank String deviceId) {}

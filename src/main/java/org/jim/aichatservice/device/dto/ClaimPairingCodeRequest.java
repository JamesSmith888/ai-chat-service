package org.jim.aichatservice.device.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ClaimPairingCodeRequest(
        @NotBlank @Size(min = 6, max = 8) String code,
        String grantType
) {}

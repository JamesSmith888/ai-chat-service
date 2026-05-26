package org.jim.aichatservice.device.dto;

public record DeviceAuthCheckResponse(
        boolean authorized,
        String grantType,
        String deviceName
) {}

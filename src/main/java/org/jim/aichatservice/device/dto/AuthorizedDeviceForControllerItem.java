package org.jim.aichatservice.device.dto;

/**
 * Compact record returned to Python agent for cross-account device routing.
 * Lists devices that this controller user is authorized to control.
 */
public record AuthorizedDeviceForControllerItem(
        Long ownerUserId,
        String deviceId,
        String deviceName,
        String grantType
) {}

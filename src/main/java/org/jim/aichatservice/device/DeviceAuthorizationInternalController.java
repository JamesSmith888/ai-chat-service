package org.jim.aichatservice.device;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.device.dto.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/v1/device/internal")
@RequiredArgsConstructor
public class DeviceAuthorizationInternalController {

    private final DeviceAuthorizationService deviceAuthorizationService;
    private final TokenService tokenService;

    /**
     * Python agent calls this to check if a controller user is authorized to access a device.
     */
    @PostMapping("/check-auth")
    public ResponseEntity<ApiResponse<DeviceAuthCheckResponse>> checkAuth(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody @Valid DeviceAuthCheckRequest request) {
        Long userId = validateAndExtractUserId(authHeader);
        boolean authorized = deviceAuthorizationService.isAuthorized(userId, request.deviceId());
        DeviceAuthCheckResponse response = new DeviceAuthCheckResponse(authorized, null, null);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Python agent calls this to grant same-account authorization when a user first connects
     * to their own desktop device.
     */
    @PostMapping("/grant-same-account")
    public ResponseEntity<ApiResponse<DeviceAuthResponse>> grantSameAccount(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody @Valid DeviceAuthGrantRequest request) {
        Long userId = validateAndExtractUserId(authHeader);
        DeviceAuthResponse response = deviceAuthorizationService.grantSameAccount(
                userId, request.deviceId(), request.deviceName(), request.grantType());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Python agent calls this to discover which cross-account devices the controller user
     * is authorized to control. Used to build the remote-device list for the mobile selector.
     */
    @PostMapping("/list-authorized-for-controller")
    public ResponseEntity<ApiResponse<List<AuthorizedDeviceForControllerItem>>> listAuthorizedForController(
            @RequestHeader("Authorization") String authHeader) {
        Long controllerId = validateAndExtractUserId(authHeader);
        List<AuthorizedDeviceForControllerItem> items =
                deviceAuthorizationService.listAuthorizedForControllerInternal(controllerId);
        return ResponseEntity.ok(ApiResponse.ok(items));
    }

    private Long validateAndExtractUserId(String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            throw new UnauthorizedException("Missing Authorization header");
        }
        String token = authHeader.startsWith("Bearer ")
                ? authHeader.substring(7)
                : authHeader;
        if (!tokenService.isInternalTokenValid(token)) {
            throw new UnauthorizedException("Invalid internal service token");
        }
        Long userId = tokenService.extractInternalUserId(token);
        if (userId == null) {
            throw new UnauthorizedException("Internal token missing required uid claim");
        }
        return userId;
    }
}

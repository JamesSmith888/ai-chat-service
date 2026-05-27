package org.jim.aichatservice.device;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.device.dto.*;
import org.jim.aichatservice.user.User;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/v1/device/auth")
@RequiredArgsConstructor
public class DeviceAuthorizationController {

    private final DeviceAuthorizationService deviceAuthorizationService;

    /**
     * Grant same-account authorization (user authorizes access to their own device).
     */
    @PostMapping("/grant")
    public ResponseEntity<ApiResponse<DeviceAuthResponse>> grant(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid DeviceAuthGrantRequest request) {
        DeviceAuthResponse response = deviceAuthorizationService.grantSameAccount(
                user.getId(), request.deviceId(), request.deviceName(), request.grantType());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Create pairing code for cross-account access (called by PC owner).
     */
    @PostMapping("/pairing-code")
    public ResponseEntity<ApiResponse<PairingCodeResponse>> createPairingCode(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid DeviceAuthGrantRequest request) {
        PairingCodeResponse code = deviceAuthorizationService.createPairingCode(
                user.getId(), request.deviceId(), request.deviceName());
        return ResponseEntity.ok(ApiResponse.ok(code));
    }

    /**
     * Claim a pairing code (called by mobile controller).
     */
    @PostMapping("/claim")
    public ResponseEntity<ApiResponse<DeviceAuthResponse>> claimPairingCode(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid ClaimPairingCodeRequest request) {
        DeviceAuthResponse response = deviceAuthorizationService.claimPairingCode(
                user.getId(), request.code(), request.grantType());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * List all devices authorized to this user (as controller).
     */
    @PostMapping("/list-controlled")
    public ResponseEntity<ApiResponse<List<DeviceAuthResponse>>> listControlled(
            @AuthenticationPrincipal User user) {
        List<DeviceAuthResponse> list = deviceAuthorizationService.listByController(user.getId());
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    /**
     * List all authorizations for devices owned by this user.
     */
    @PostMapping("/list-owned")
    public ResponseEntity<ApiResponse<List<DeviceAuthResponse>>> listOwned(
            @AuthenticationPrincipal User user) {
        List<DeviceAuthResponse> list = deviceAuthorizationService.listByOwner(user.getId());
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    /**
     * Revoke an authorization.
     */
    @PostMapping("/revoke")
    public ResponseEntity<ApiResponse<Boolean>> revoke(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid DeviceAuthRevokeRequest request) {
        boolean result = deviceAuthorizationService.revoke(request.authorizationId(), user.getId());
        return ResponseEntity.ok(ApiResponse.ok(result));
    }
}

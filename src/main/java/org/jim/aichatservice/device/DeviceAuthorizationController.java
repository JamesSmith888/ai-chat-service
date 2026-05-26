package org.jim.aichatservice.device;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.device.dto.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.jim.aichatservice.user.User;
import org.jim.aichatservice.user.UserRepository;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/v1/device/auth")
@RequiredArgsConstructor
public class DeviceAuthorizationController {

    private final DeviceAuthorizationService deviceAuthorizationService;
    private final UserRepository userRepository;

    /**
     * Grant same-account authorization (user authorizes access to their own device).
     */
    @PostMapping("/grant")
    public ResponseEntity<ApiResponse<DeviceAuthResponse>> grant(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid DeviceAuthGrantRequest request) {
        Long userId = resolveUserId(userDetails);
        DeviceAuthResponse response = deviceAuthorizationService.grantSameAccount(
                userId, request.deviceId(), request.deviceName(), request.grantType());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Create pairing code for cross-account access (called by PC owner).
     */
    @PostMapping("/pairing-code")
    public ResponseEntity<ApiResponse<PairingCodeResponse>> createPairingCode(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid DeviceAuthGrantRequest request) {
        Long userId = resolveUserId(userDetails);
        String code = deviceAuthorizationService.createPairingCode(
                userId, request.deviceId(), request.deviceName());
        return ResponseEntity.ok(ApiResponse.ok(new PairingCodeResponse(code)));
    }

    /**
     * Claim a pairing code (called by mobile controller).
     */
    @PostMapping("/claim")
    public ResponseEntity<ApiResponse<DeviceAuthResponse>> claimPairingCode(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid ClaimPairingCodeRequest request) {
        Long userId = resolveUserId(userDetails);
        DeviceAuthResponse response = deviceAuthorizationService.claimPairingCode(
                userId, request.code(), request.grantType());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * List all devices authorized to this user (as controller).
     */
    @PostMapping("/list-controlled")
    public ResponseEntity<ApiResponse<List<DeviceAuthResponse>>> listControlled(
            @AuthenticationPrincipal UserDetails userDetails) {
        Long userId = resolveUserId(userDetails);
        List<DeviceAuthResponse> list = deviceAuthorizationService.listByController(userId);
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    /**
     * List all authorizations for devices owned by this user.
     */
    @PostMapping("/list-owned")
    public ResponseEntity<ApiResponse<List<DeviceAuthResponse>>> listOwned(
            @AuthenticationPrincipal UserDetails userDetails) {
        Long userId = resolveUserId(userDetails);
        List<DeviceAuthResponse> list = deviceAuthorizationService.listByOwner(userId);
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    /**
     * Revoke an authorization.
     */
    @PostMapping("/revoke")
    public ResponseEntity<ApiResponse<Boolean>> revoke(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid DeviceAuthRevokeRequest request) {
        Long userId = resolveUserId(userDetails);
        boolean result = deviceAuthorizationService.revoke(request.authorizationId(), userId);
        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    private Long resolveUserId(UserDetails userDetails) {
        if (userDetails == null) {
            throw new UnauthorizedException("Not authenticated");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new UnauthorizedException("User not found"));
        return user.getId();
    }
}

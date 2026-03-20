package org.jim.aichatservice.apiconfig;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.apiconfig.dto.*;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.user.User;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/apiconfig")
@RequiredArgsConstructor
public class UserApiConfigController {

    private final UserApiConfigService apiConfigService;

    /**
     * Create a new API key configuration.
     * The new config is NOT auto-activated — use {@code /activate} separately.
     */
    @PostMapping("/create")
    public ResponseEntity<ApiResponse<UserApiConfigResponse>> create(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UserApiConfigCreateRequest request) {
        UserApiConfigResponse response = apiConfigService.create(user, request);
        return ResponseEntity.status(201).body(ApiResponse.ok(response));
    }

    /**
     * Update an existing API key configuration by ID.
     * Null fields are ignored (keep existing values).
     * Does NOT change the active state — use {@code /activate} for that.
     */
    @PostMapping("/update")
    public ResponseEntity<ApiResponse<UserApiConfigResponse>> update(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UserApiConfigUpdateRequest request) {
        UserApiConfigResponse response = apiConfigService.update(user, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /** List all API configs for the authenticated user (keys are masked). */
    @PostMapping("/list")
    public ResponseEntity<ApiResponse<UserApiConfigListResponse>> list(
            @AuthenticationPrincipal User user) {
        UserApiConfigListResponse response = apiConfigService.list(user);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /** Activate a specific config, deactivating all others. */
    @PostMapping("/activate")
    public ResponseEntity<ApiResponse<UserApiConfigResponse>> activate(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UserApiConfigActivateRequest request) {
        UserApiConfigResponse response = apiConfigService.activate(user, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /** Deactivate all configs (switch back to platform default). */
    @PostMapping("/deactivate")
    public ResponseEntity<ApiResponse<Void>> deactivate(
            @AuthenticationPrincipal User user) {
        apiConfigService.deactivateAll(user);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    /** Delete an API config. */
    @PostMapping("/delete")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UserApiConfigDeleteRequest request) {
        apiConfigService.delete(user, request);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    /** Get the currently active API config (key masked), or null if none is active. */
    @PostMapping("/active")
    public ResponseEntity<ApiResponse<UserApiConfigResponse>> getActive(
            @AuthenticationPrincipal User user) {
        UserApiConfigResponse response = apiConfigService.getActive(user);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}

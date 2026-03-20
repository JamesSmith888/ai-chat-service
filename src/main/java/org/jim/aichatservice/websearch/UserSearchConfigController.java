package org.jim.aichatservice.websearch;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.user.User;
import org.jim.aichatservice.websearch.dto.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/websearch")
@RequiredArgsConstructor
public class UserSearchConfigController {

    private final UserSearchConfigService searchConfigService;

    /** Save (upsert) a web search API key for the given provider. */
    @PostMapping("/save")
    public ResponseEntity<ApiResponse<UserSearchConfigResponse>> save(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UserSearchConfigSaveRequest request) {
        UserSearchConfigResponse response = searchConfigService.save(user, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /** List all saved web search configs (keys masked). */
    @PostMapping("/list")
    public ResponseEntity<ApiResponse<UserSearchConfigListResponse>> list(
            @AuthenticationPrincipal User user) {
        UserSearchConfigListResponse response = searchConfigService.list(user);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /** Activate a specific config, deactivating all others. */
    @PostMapping("/activate")
    public ResponseEntity<ApiResponse<UserSearchConfigResponse>> activate(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UserSearchConfigActivateRequest request) {
        UserSearchConfigResponse response = searchConfigService.activate(user, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /** Deactivate all configs (revert to DuckDuckGo / server default). */
    @PostMapping("/deactivate")
    public ResponseEntity<ApiResponse<Void>> deactivate(
            @AuthenticationPrincipal User user) {
        searchConfigService.deactivateAll(user);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    /** Delete a web search config by ID. */
    @PostMapping("/delete")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UserSearchConfigDeleteRequest request) {
        searchConfigService.delete(user, request);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    /** Get the currently active web search config (key masked), or null if none. */
    @PostMapping("/active")
    public ResponseEntity<ApiResponse<UserSearchConfigResponse>> getActive(
            @AuthenticationPrincipal User user) {
        UserSearchConfigResponse response = searchConfigService.getActive(user);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}

package org.jim.aichatservice.mcp;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.mcp.dto.*;
import org.jim.aichatservice.user.User;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/mcp/servers")
@RequiredArgsConstructor
public class McpServerConfigController {

    private final McpServerConfigService mcpService;

    @PostMapping("/create")
    public ResponseEntity<ApiResponse<McpServerResponse>> create(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid McpServerCreateRequest request) {
        McpServerResponse response = mcpService.create(user, request);
        return ResponseEntity.status(201).body(ApiResponse.ok(response));
    }

    @PostMapping("/list")
    public ResponseEntity<ApiResponse<McpServerListResponse>> list(
            @AuthenticationPrincipal User user) {
        McpServerListResponse response = mcpService.listByUser(user);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /** Update name, url, requiresAuth, and/or headers of an existing server. */
    @PostMapping("/update")
    public ResponseEntity<ApiResponse<McpServerResponse>> update(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid McpServerUpdateRequest request) {
        McpServerResponse response = mcpService.update(user, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/delete")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid McpServerDeleteRequest request) {
        mcpService.delete(user, request);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PostMapping("/toggle")
    public ResponseEntity<ApiResponse<McpServerResponse>> toggle(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid McpServerToggleRequest request) {
        McpServerResponse response = mcpService.toggle(user, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/import")
    public ResponseEntity<ApiResponse<McpServerImportResponse>> importServers(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid McpServerImportRequest request) {
        McpServerImportResponse response = mcpService.importServers(user, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/inspect")
    public ResponseEntity<ApiResponse<McpServerInspectResponse>> inspect(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid McpServerInspectRequest request) {
        McpServerInspectResponse response = mcpService.inspect(user, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}


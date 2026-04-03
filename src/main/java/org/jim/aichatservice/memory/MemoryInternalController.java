package org.jim.aichatservice.memory;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.memory.dto.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Internal REST controller for the Python ai-chat-agent service.
 *
 * <p>All endpoints require a valid internal JWT in {@code Authorization: Bearer <token>}
 * and the target user ID in {@code X-User-Id}.  The {@link org.jim.aichatservice.auth.JwtFilter}
 * is bypassed for {@code /api/v1/memory/internal/**} paths; validation happens here.</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/memory/internal")
@RequiredArgsConstructor
public class MemoryInternalController {

    private final MemoryService memoryService;
    private final TokenService  tokenService;

    // ── PUT ──────────────────────────────────────────────────────────────────

    @PostMapping("/put")
    public ResponseEntity<ApiResponse<MemoryResponse>> put(
            @RequestHeader("Authorization") String authHeader,
            @RequestHeader("X-User-Id") Long userId,
            @RequestBody @Valid MemoryPutRequest request) {

        validateInternalToken(authHeader);
        MemoryResponse response = memoryService.put(userId, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    // ── GET ───────────────────────────────────────────────────────────────────

    @PostMapping("/get")
    public ResponseEntity<ApiResponse<MemoryResponse>> get(
            @RequestHeader("Authorization") String authHeader,
            @RequestHeader("X-User-Id") Long userId,
            @RequestBody @Valid MemoryGetRequest request) {

        validateInternalToken(authHeader);
        return memoryService.get(userId, request)
                .map(r -> ResponseEntity.ok(ApiResponse.ok(r)))
                .orElseGet(() -> ResponseEntity.ok(ApiResponse.ok(null)));
    }

    // ── SEARCH ────────────────────────────────────────────────────────────────

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<MemoryListResponse>> search(
            @RequestHeader("Authorization") String authHeader,
            @RequestHeader("X-User-Id") Long userId,
            @RequestBody @Valid MemorySearchRequest request) {

        validateInternalToken(authHeader);
        MemoryListResponse response = memoryService.search(userId, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    // ── LIST ──────────────────────────────────────────────────────────────────

    @PostMapping("/list")
    public ResponseEntity<ApiResponse<MemoryListResponse>> list(
            @RequestHeader("Authorization") String authHeader,
            @RequestHeader("X-User-Id") Long userId,
            @RequestBody @Valid MemoryListByTypeRequest request) {

        validateInternalToken(authHeader);
        MemoryListResponse response = request.memoryType() != null
                ? memoryService.listByType(userId, request.memoryType())
                : memoryService.listAll(userId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    // ── DELETE ────────────────────────────────────────────────────────────────

    @PostMapping("/delete")
    public ResponseEntity<ApiResponse<MemoryOperationResponse>> delete(
            @RequestHeader("Authorization") String authHeader,
            @RequestHeader("X-User-Id") Long userId,
            @RequestBody @Valid MemoryDeleteRequest request) {

        validateInternalToken(authHeader);
        memoryService.delete(userId, request);
        return ResponseEntity.ok(ApiResponse.ok(new MemoryOperationResponse(true, "Memory deleted")));
    }

    // ── BATCH RETRIEVE ───────────────────────────────────────────────────────

    @PostMapping("/batch-retrieve")
    public ResponseEntity<ApiResponse<MemoryBatchRetrieveResponse>> batchRetrieve(
            @RequestHeader("Authorization") String authHeader,
            @RequestHeader("X-User-Id") Long userId,
            @RequestBody @Valid MemoryBatchRetrieveRequest request) {

        validateInternalToken(authHeader);
        MemoryBatchRetrieveResponse response = memoryService.batchRetrieve(userId, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void validateInternalToken(String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            throw new UnauthorizedException("Missing Authorization header");
        }
        String token = authHeader.startsWith("Bearer ")
                ? authHeader.substring(7)
                : authHeader;
        if (!tokenService.isInternalTokenValid(token)) {
            throw new UnauthorizedException("Invalid internal service token");
        }
    }
}

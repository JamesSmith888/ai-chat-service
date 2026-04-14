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
 * <p>All endpoints require a valid internal JWT in {@code Authorization: Bearer <token>}.
 * The user ID is extracted from the JWT {@code uid} claim — relying on a separately
 * supplied {@code X-User-Id} header is prohibited (OWASP A01: forgeable header).
 * The {@link org.jim.aichatservice.auth.JwtFilter} is bypassed for
 * {@code /api/v1/memory/internal/**} paths; validation happens here via
 * {@code validateAndExtractUserId}.</p>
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
            @RequestBody @Valid MemoryPutRequest request) {

        Long userId = validateAndExtractUserId(authHeader);
        MemoryResponse response = memoryService.put(userId, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    // ── GET ───────────────────────────────────────────────────────────────────

    @PostMapping("/get")
    public ResponseEntity<ApiResponse<MemoryResponse>> get(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody @Valid MemoryGetRequest request) {

        Long userId = validateAndExtractUserId(authHeader);
        return memoryService.get(userId, request)
                .map(r -> ResponseEntity.ok(ApiResponse.ok(r)))
                .orElseGet(() -> ResponseEntity.ok(ApiResponse.ok(null)));
    }

    // ── SEARCH ────────────────────────────────────────────────────────────────

    @PostMapping("/search")
    public ResponseEntity<ApiResponse<MemoryListResponse>> search(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody @Valid MemorySearchRequest request) {

        Long userId = validateAndExtractUserId(authHeader);
        MemoryListResponse response = memoryService.search(userId, request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    // ── LIST ──────────────────────────────────────────────────────────────────

    @PostMapping("/list")
    public ResponseEntity<ApiResponse<MemoryListResponse>> list(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody @Valid MemoryListByTypeRequest request) {

        Long userId = validateAndExtractUserId(authHeader);
        MemoryListResponse response = request.memoryType() != null
                ? memoryService.listByType(userId, request.memoryType())
                : memoryService.listAll(userId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    // ── DELETE ────────────────────────────────────────────────────────────────

    @PostMapping("/delete")
    public ResponseEntity<ApiResponse<MemoryOperationResponse>> delete(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody @Valid MemoryDeleteRequest request) {

        Long userId = validateAndExtractUserId(authHeader);
        memoryService.delete(userId, request);
        return ResponseEntity.ok(ApiResponse.ok(new MemoryOperationResponse(true, "Memory deleted")));
    }

    // ── BATCH RETRIEVE ───────────────────────────────────────────────────────

    @PostMapping("/batch-retrieve")
    public ResponseEntity<ApiResponse<MemoryBatchRetrieveResponse>> batchRetrieve(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody @Valid MemoryBatchRetrieveRequest request) {

        Long userId = validateAndExtractUserId(authHeader);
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

    /**
     * Validate the internal JWT and extract the embedded {@code uid} claim.
     * Throws {@link UnauthorizedException} if the token is invalid or the
     * uid claim is absent — the caller must not proceed without a verified user id.
     */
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

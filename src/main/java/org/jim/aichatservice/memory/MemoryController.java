package org.jim.aichatservice.memory;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.memory.dto.*;
import org.jim.aichatservice.user.User;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * User-facing REST controller for memory management.
 *
 * <p>Allows authenticated users to list and delete their own stored memories.
 * Writing memories is handled exclusively by the Python agent via the internal
 * controller to keep extraction / embedding logic on the agent side.</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/memory")
@RequiredArgsConstructor
public class MemoryController {

    private final MemoryService memoryService;

    /**
     * List memories.  Pass an optional {@code memoryType} to filter by type;
     * omit it (or send {@code null}) to list all memories.
     */
    @PostMapping("/list")
    public ResponseEntity<ApiResponse<MemoryListResponse>> list(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid MemoryUserListRequest request) {

        MemoryListResponse response = request.memoryType() != null
                ? memoryService.listByType(user.getId(), request.memoryType())
                : memoryService.listAll(user.getId());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Delete a single memory entry by its UUID.
     */
    @PostMapping("/delete")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid MemoryUserDeleteRequest request) {

        memoryService.deleteById(user.getId(), UUID.fromString(request.id()));
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    /**
     * Clear ALL memories for the current user.
     * Flutter should present a confirmation dialog before calling this.
     */
    @PostMapping("/clear")
    public ResponseEntity<ApiResponse<MemoryOperationResponse>> clear(
            @AuthenticationPrincipal User user) {

        memoryService.clearAll(user.getId());
        log.info("Cleared all memories, userId={}", user.getId());
        return ResponseEntity.ok(ApiResponse.ok(
                new MemoryOperationResponse(true, "All memories cleared")));
    }
}

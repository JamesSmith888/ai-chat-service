package org.jim.aichatservice.marketplace;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.marketplace.dto.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Admin-only marketplace management endpoints.
 * Access is restricted to users with role ADMIN via {@code SecurityConfig}.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/marketplace/admin")
@RequiredArgsConstructor
public class MarketplaceAdminController {

    private final MarketplaceAdminService adminService;

    // ── Items ─────────────────────────────────────────────────────────────

    @PostMapping("/items/create")
    public ResponseEntity<ApiResponse<MarketplaceItemSummary>> createItem(
            @RequestBody @Valid MarketplaceAdminItemRequest request) {
        return ResponseEntity.status(201).body(ApiResponse.ok(adminService.createItem(request)));
    }

    @PostMapping("/items/update")
    public ResponseEntity<ApiResponse<MarketplaceItemSummary>> updateItem(
            @RequestBody @Valid MarketplaceAdminItemRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.updateItem(request)));
    }

    @PostMapping("/items/delete")
    public ResponseEntity<ApiResponse<Void>> deleteItem(
            @RequestBody @Valid MarketplaceItemDeleteRequest request) {
        adminService.deleteItem(request);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    // ── Categories ────────────────────────────────────────────────────────

    @PostMapping("/categories/create")
    public ResponseEntity<ApiResponse<MarketplaceCategoryResponse>> createCategory(
            @RequestBody @Valid MarketplaceAdminCategoryRequest request) {
        return ResponseEntity.status(201).body(ApiResponse.ok(adminService.createCategory(request)));
    }

    @PostMapping("/categories/update")
    public ResponseEntity<ApiResponse<MarketplaceCategoryResponse>> updateCategory(
            @RequestBody @Valid MarketplaceAdminCategoryRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.updateCategory(request)));
    }

    @PostMapping("/categories/delete")
    public ResponseEntity<ApiResponse<Void>> deleteCategory(
            @RequestBody @Valid MarketplaceCategoryDeleteRequest request) {
        adminService.deleteCategory(request);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    // ── Registries ────────────────────────────────────────────────────────

    @PostMapping("/registries/create")
    public ResponseEntity<ApiResponse<MarketplaceRegistryResponse>> createRegistry(
            @RequestBody @Valid MarketplaceAdminRegistryRequest request) {
        return ResponseEntity.status(201).body(ApiResponse.ok(adminService.createRegistry(request)));
    }

    @PostMapping("/registries/update")
    public ResponseEntity<ApiResponse<MarketplaceRegistryResponse>> updateRegistry(
            @RequestBody @Valid MarketplaceAdminRegistryRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.updateRegistry(request)));
    }

    @PostMapping("/registries/delete")
    public ResponseEntity<ApiResponse<Void>> deleteRegistry(
            @RequestBody @Valid MarketplaceRegistryDeleteRequest request) {
        adminService.deleteRegistry(request);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}

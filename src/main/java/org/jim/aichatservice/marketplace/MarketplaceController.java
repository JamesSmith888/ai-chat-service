package org.jim.aichatservice.marketplace;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.marketplace.dto.*;
import org.jim.aichatservice.user.User;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Public-facing marketplace endpoints.
 *
 * <ul>
 *   <li>Browse/search/categories/registries — open to everyone (no JWT required)</li>
 *   <li>Detail — open to everyone; authenticated users also get their own rating and install status</li>
 *   <li>Install / Uninstall / Rate — require a valid user JWT</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/marketplace")
@RequiredArgsConstructor
public class MarketplaceController {

    private final MarketplaceService marketplaceService;

    /** Paginated item list with optional type/category/keyword/sort filters. */
    @PostMapping("/list")
    public ResponseEntity<ApiResponse<MarketplaceListResponse>> list(
            @RequestBody @Valid MarketplaceListRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(marketplaceService.listItems(request)));
    }

    /** Featured items (admin-curated), limited to the top 10. */
    @PostMapping("/featured")
    public ResponseEntity<ApiResponse<MarketplaceFeaturedResponse>> featured(
            @RequestBody @Valid MarketplaceFeaturedRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(marketplaceService.getFeatured(request)));
    }

    /** Category list, optionally filtered by itemType. */
    @PostMapping("/categories")
    public ResponseEntity<ApiResponse<MarketplaceCategoriesResponse>> categories(
            @RequestBody @Valid MarketplaceCategoriesRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(marketplaceService.getCategories(request)));
    }

    /**
     * Full item detail. When a valid JWT is present the response also includes
     * {@code userRating} and {@code installed}; otherwise both are null/false.
     */
    @PostMapping("/detail")
    public ResponseEntity<ApiResponse<MarketplaceItemDetail>> detail(
            @RequestBody @Valid MarketplaceDetailRequest request,
            @AuthenticationPrincipal User callerUser) {
        return ResponseEntity.ok(
                ApiResponse.ok(marketplaceService.getDetail(request, callerUser)));
    }

    /** One-click install: creates the MCP / Skill config in the user's account. */
    @PostMapping("/install")
    public ResponseEntity<ApiResponse<Void>> install(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid MarketplaceInstallRequest request) {
        marketplaceService.install(user, request);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    /**
     * Remove the install record (does NOT delete the user's MCP/Skill config —
     * that lives in its own settings page).
     */
    @PostMapping("/uninstall")
    public ResponseEntity<ApiResponse<Void>> uninstall(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid MarketplaceUninstallRequest request) {
        marketplaceService.uninstall(user, request);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    /** Upsert a 1–5 star rating for an item. */
    @PostMapping("/rate")
    public ResponseEntity<ApiResponse<Void>> rate(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid MarketplaceRateRequest request) {
        marketplaceService.rate(user, request);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    /** Third-party MCP / Skills registry links. */
    @PostMapping("/registries")
    public ResponseEntity<ApiResponse<MarketplaceRegistriesResponse>> registries() {
        return ResponseEntity.ok(ApiResponse.ok(marketplaceService.getRegistries()));
    }

    /** Returns the IDs of all marketplace items the current user has installed. */
    @PostMapping("/my-installs")
    public ResponseEntity<ApiResponse<MarketplaceMyInstallsResponse>> myInstalls(
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(ApiResponse.ok(marketplaceService.getMyInstalls(user)));
    }
}

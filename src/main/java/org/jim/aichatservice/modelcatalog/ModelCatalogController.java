package org.jim.aichatservice.modelcatalog;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.modelcatalog.dto.ModelCatalogEntryResponse;
import org.jim.aichatservice.modelcatalog.dto.ModelCatalogUnknownResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

/**
 * User-facing read APIs for the model catalog (browse + observability).
 * Bearer JWT enforced by Spring Security at the route level (see
 * {@code SecurityConfig}: {@code /api/v1/model-catalog/**} → authenticated).
 *
 * <p>Admin write endpoints (create/update/delete) are deliberately omitted
 * for now — the operator workflow is to author Flyway migrations.  When a
 * proper {@code users.role=ADMIN} surface lands, mutating endpoints will be
 * added under {@code /api/v1/model-catalog/admin/} guarded by
 * {@code .hasRole("ADMIN")}.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/model-catalog")
@RequiredArgsConstructor
public class ModelCatalogController {

    /** Default observation window for the recent-unknowns feed. */
    private static final Duration UNKNOWN_RECENT_WINDOW = Duration.ofDays(30);

    private final ModelCatalogService catalogService;

    @PostMapping("/list")
    public ResponseEntity<ApiResponse<List<ModelCatalogEntryResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.ok(catalogService.listAll()));
    }

    @PostMapping("/admin/unknowns")
    public ResponseEntity<ApiResponse<List<ModelCatalogUnknownResponse>>> recentUnknowns() {
        // TODO(role-based-auth): once users.role=ADMIN is in place, move this
        // route under /admin/** and require .hasRole("ADMIN") in SecurityConfig.
        // For now the route is authenticated-only and we rely on operator
        // discipline to consume it from the admin UI.
        return ResponseEntity.ok(ApiResponse.ok(
                catalogService.listRecentUnknowns(UNKNOWN_RECENT_WINDOW)));
    }
}

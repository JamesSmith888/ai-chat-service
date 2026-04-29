package org.jim.aichatservice.modelcatalog;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.jim.aichatservice.modelcatalog.dto.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Internal API for the Python ai-chat-agent service.
 *
 * <p>All endpoints validate the shared INTERNAL_JWT_SECRET inside the
 * controller (consistent with the {@code apiconfig} / {@code mcp} / {@code skills}
 * internal controllers).  Uses {@link TokenService#extractInternalUserId} to
 * adhere to core constraint #5 — never trusts a forgeable {@code X-User-Id}
 * header.  For catalog reads the {@code uid} claim is not strictly required
 * (the catalog is global) but the same validator is used so that token-issuance
 * paths are uniform.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/model-catalog/internal")
@RequiredArgsConstructor
public class ModelCatalogInternalController {

    private final ModelCatalogService catalogService;
    private final TokenService tokenService;

    @PostMapping("/resolve")
    public ResponseEntity<ApiResponse<ModelCatalogResolveResponse>> resolve(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestBody @Valid ModelCatalogResolveRequest request) {
        validate(authorizationHeader);
        ModelCatalogResolveResponse response = catalogService.resolve(request.provider(), request.model());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/list-all")
    public ResponseEntity<ApiResponse<List<ModelCatalogEntryResponse>>> listAll(
            @RequestHeader("Authorization") String authorizationHeader) {
        validate(authorizationHeader);
        List<ModelCatalogEntryResponse> entries = catalogService.listAll();
        log.info("model_catalog internal list-all, count={}", entries.size());
        return ResponseEntity.ok(ApiResponse.ok(entries));
    }

    @PostMapping("/report-unknown")
    public ResponseEntity<ApiResponse<Void>> reportUnknown(
            @RequestHeader("Authorization") String authorizationHeader,
            @RequestBody @Valid ModelCatalogReportUnknownRequest request) {
        validate(authorizationHeader);
        catalogService.reportUnknown(request.provider(), request.model());
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    private void validate(String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            throw new UnauthorizedException("Missing Authorization header");
        }
        String token = authorizationHeader.startsWith("Bearer ")
                ? authorizationHeader.substring(7)
                : authorizationHeader;
        if (!tokenService.isInternalTokenValid(token)) {
            throw new UnauthorizedException("Invalid internal service token");
        }
    }
}

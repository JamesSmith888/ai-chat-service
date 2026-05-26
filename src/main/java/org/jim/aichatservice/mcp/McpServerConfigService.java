package org.jim.aichatservice.mcp;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.mcp.dto.*;
import org.jim.aichatservice.user.User;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class McpServerConfigService {

    private final McpServerConfigRepository repository;
    private final McpHeadersCrypto headersCrypto;
    private final TokenService tokenService;
    @Qualifier("agentRestClient")
    private final RestClient restClient;

    // ── Public API ────────────────────────────────────────────────────────────

    @Transactional(timeout = 30)
    public McpServerResponse create(User user, McpServerCreateRequest request) {
        if (repository.existsByUserIdAndName(user.getId(), request.name())) {
            throw new BadRequestException("MCP server name already exists: " + request.name());
        }
        McpServerConfig config = McpServerConfig.builder()
                .user(user)
                .name(request.name())
                .url(request.url())
                .requiresAuth(Boolean.TRUE.equals(request.requiresAuth()))
                .headersEncrypted(headersCrypto.encrypt(request.headers()))
                .build();
        config = repository.save(config);
        log.info("MCP server config created, userId={} name={} hasHeaders={}", user.getId(), config.getName(), config.getHeadersEncrypted() != null);
        invalidatePythonMcpCacheAsync(String.valueOf(user.getId()));
        return toResponse(config);
    }

    @Transactional(readOnly = true)
    public McpServerListResponse listByUser(User user) {
        List<McpServerResponse> servers = repository
                .findAllByUserIdOrderByCreatedAtAsc(user.getId())
                .stream()
                .map(this::toResponse)
                .toList();
        return new McpServerListResponse(servers);
    }

    @Transactional(timeout = 30)
    public McpServerResponse update(User user, McpServerUpdateRequest request) {
        McpServerConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("MCP server not found"));
        // Apply only provided (non-null) fields
        if (request.name() != null && !request.name().isBlank()) {
            // Check new name uniqueness if it changed
            if (!request.name().equals(config.getName()) &&
                    repository.existsByUserIdAndName(user.getId(), request.name())) {
                throw new BadRequestException("MCP server name already exists: " + request.name());
            }
            config.setName(request.name());
        }
        if (request.url() != null && !request.url().isBlank()) {
            config.setUrl(request.url());
        }
        if (request.requiresAuth() != null) {
            config.setRequiresAuth(request.requiresAuth());
        }
        // null headers → leave unchanged; empty map → clear headers; non-empty → replace
        if (request.headers() != null) {
            config.setHeadersEncrypted(headersCrypto.encrypt(request.headers()));
        }
        config.setUpdatedAt(Instant.now());
        config = repository.save(config);
        log.info("MCP server config updated, userId={} id={}", user.getId(), request.id());
        invalidatePythonMcpCacheAsync(String.valueOf(user.getId()));
        return toResponse(config);
    }

    @Transactional(timeout = 30)
    public void delete(User user, McpServerDeleteRequest request) {
        McpServerConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("MCP server not found"));
        repository.delete(config);
        log.info("MCP server config deleted, userId={} id={}", user.getId(), request.id());
        invalidatePythonMcpCacheAsync(String.valueOf(user.getId()));
    }

    /**
     * Idempotent delete-by-name used by the marketplace uninstall flow so that
     * uninstalling an MCP item also removes the corresponding row from
     * {@code mcp_server_configs}.  Mirrors {@code UserSkillService#deleteByNameIfExists}
     * so install / uninstall / re-install round-trips remain symmetric.  Without
     * this hook, a marketplace MCP uninstall left an orphan row behind and the
     * subsequent re-install threw "MCP server name already exists".
     */
    @Transactional(timeout = 30)
    public void deleteByNameIfExists(User user, String name) {
        repository.findByUserIdAndName(user.getId(), name).ifPresent(config -> {
            repository.delete(config);
            log.info("MCP server config deleted via marketplace uninstall, userId={} name={}", user.getId(), name);
            invalidatePythonMcpCacheAsync(String.valueOf(user.getId()));
        });
    }

    @Transactional(timeout = 30)
    public McpServerResponse toggle(User user, McpServerToggleRequest request) {
        McpServerConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("MCP server not found"));
        config.setEnabled(request.enabled());
        config.setUpdatedAt(Instant.now());
        config = repository.save(config);
        log.info("MCP server config toggled, userId={} id={} enabled={}", user.getId(), request.id(), request.enabled());
        invalidatePythonMcpCacheAsync(String.valueOf(user.getId()));
        return toResponse(config);
    }

    @Transactional(timeout = 30)
    public McpServerImportResponse importServers(User user, McpServerImportRequest request) {
        int imported = 0;
        List<String> skippedNames = new ArrayList<>();

        for (McpServerCreateRequest item : request.servers()) {
            if (repository.existsByUserIdAndName(user.getId(), item.name())) {
                skippedNames.add(item.name());
                continue;
            }
            McpServerConfig config = McpServerConfig.builder()
                    .user(user)
                    .name(item.name())
                    .url(item.url())
                    .requiresAuth(Boolean.TRUE.equals(item.requiresAuth()))
                    .headersEncrypted(headersCrypto.encrypt(item.headers()))
                    .build();
            repository.save(config);
            imported++;
        }

        log.info("MCP servers imported, userId={} imported={} skipped={}", user.getId(), imported, skippedNames.size());
        invalidatePythonMcpCacheAsync(String.valueOf(user.getId()));
        return new McpServerImportResponse(imported, skippedNames.size(), skippedNames);
    }

    @Transactional(readOnly = true)
    public McpServerInspectResponse inspect(User user, McpServerInspectRequest request) {
        McpServerConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("MCP server not found"));

        log.info("MCP server inspect requested, userId={} name={} url={}", user.getId(), config.getName(), config.getUrl());

        // Decrypt headers for forwarding to Python agent.  If decryption fails (e.g.
        // API_KEY_ENCRYPTION_SECRET rotation), fall back to no headers so the inspect
        // call can still reach the upstream URL — the user can then re-enter the
        // headers in the UI.
        Map<String, String> headers = safeDecryptHeaders(config);

        try {
            McpServerInspectResponse result = restClient.post()
                    .uri("/api/v1/mcp/inspect")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new McpInspectUrlRequest(config.getUrl(), headers.isEmpty() ? null : headers))
                    .retrieve()
                    .body(McpServerInspectResponse.class);
            if (result == null) {
                return new McpServerInspectResponse(List.of(), List.of(), List.of());
            }
            log.info("MCP server inspect completed, userId={} name={} tools={} resources={} prompts={}",
                    user.getId(), config.getName(),
                    result.tools().size(), result.resources().size(), result.prompts().size());
            return result;
        } catch (RestClientException exc) {
            log.warn("MCP inspect call to agent failed, userId={} name={} error={}", user.getId(), config.getName(), exc.getMessage());
            return new McpServerInspectResponse(List.of(), List.of(), List.of());
        }
    }

    // ── Internal API (Python agent) ───────────────────────────────────────────

    @Transactional(readOnly = true)
    public McpServerInternalListResponse listEnabledByUserId(Long userId) {
        List<McpServerInternalListResponse.McpServerInternalItem> servers = repository
                .findAllByUserIdAndEnabledTrueOrderByCreatedAtAsc(userId)
                .stream()
                .map(c -> new McpServerInternalListResponse.McpServerInternalItem(
                        c.getId().toString(),
                        c.getName(),
                        c.getUrl(),
                        c.isRequiresAuth(),
                        safeDecryptHeaders(c)  // decrypted plaintext for Python; empty map on decrypt failure
                ))
                .toList();
        return new McpServerInternalListResponse(servers);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private McpServerResponse toResponse(McpServerConfig config) {
        Map<String, String> decrypted = safeDecryptHeaders(config);
        Map<String, String> masked = decrypted.isEmpty() ? null : McpHeadersCrypto.maskValues(decrypted);
        return new McpServerResponse(
                config.getId(),
                config.getName(),
                config.getUrl(),
                config.isEnabled(),
                config.isRequiresAuth(),
                config.getCreatedAt(),
                masked
        );
    }

    /**
     * Decrypt headers tolerantly: returns an empty map (instead of throwing) if the
     * ciphertext is unreadable.  Logged at WARN so operators can detect stale entries
     * after a key rotation, but the per-request flow is preserved.
     */
    private Map<String, String> safeDecryptHeaders(McpServerConfig config) {
        try {
            return headersCrypto.decrypt(config.getHeadersEncrypted());
        } catch (McpHeadersCrypto.McpHeadersDecryptionException e) {
            log.warn("Failed to decrypt MCP headers, configId={} name={} reason={}",
                    config.getId(), config.getName(), e.getMessage());
            return Collections.emptyMap();
        }
    }

    @Async
    public void invalidatePythonMcpCacheAsync(String userId) {
        String token = tokenService.generateInternalTokenForUser(userId);
        try {
            restClient.post()
                    .uri("/api/v1/mcp/cache/invalidate")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toBodilessEntity();
            log.info("python mcp cache invalidated, userId={}", userId);
        } catch (RestClientException e) {
            log.warn("python mcp cache invalidation failed, userId={} error={}", userId, e.getMessage());
        }
    }
}


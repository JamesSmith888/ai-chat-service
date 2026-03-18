package org.jim.aichatservice.mcp;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.mcp.dto.*;
import org.jim.aichatservice.user.User;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class McpServerConfigService {

    private final McpServerConfigRepository repository;
    @Qualifier("agentRestClient")
    private final RestClient restClient;

    @Transactional
    public McpServerResponse create(User user, McpServerCreateRequest request) {
        if (repository.existsByUserIdAndName(user.getId(), request.name())) {
            throw new BadRequestException("MCP server name already exists: " + request.name());
        }
        McpServerConfig config = McpServerConfig.builder()
                .user(user)
                .name(request.name())
                .url(request.url())
                .requiresAuth(Boolean.TRUE.equals(request.requiresAuth()))
                .build();
        config = repository.save(config);
        log.info("MCP server config created, userId={} name={}", user.getId(), config.getName());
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

    @Transactional
    public void delete(User user, McpServerDeleteRequest request) {
        McpServerConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("MCP server not found"));
        repository.delete(config);
        log.info("MCP server config deleted, userId={} id={}", user.getId(), request.id());
    }

    @Transactional
    public McpServerResponse toggle(User user, McpServerToggleRequest request) {
        McpServerConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("MCP server not found"));
        config.setEnabled(request.enabled());
        config.setUpdatedAt(Instant.now());
        config = repository.save(config);
        log.info("MCP server config toggled, userId={} id={} enabled={}", user.getId(), request.id(), request.enabled());
        return toResponse(config);
    }

    @Transactional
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
                    .build();
            repository.save(config);
            imported++;
        }

        log.info("MCP servers imported, userId={} imported={} skipped={}", user.getId(), imported, skippedNames.size());
        return new McpServerImportResponse(imported, skippedNames.size(), skippedNames);
    }

    @Transactional(readOnly = true)
    public McpServerInspectResponse inspect(User user, McpServerInspectRequest request) {
        McpServerConfig config = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("MCP server not found"));

        log.info("MCP server inspect requested, userId={} name={} url={}", user.getId(), config.getName(), config.getUrl());

        try {
            McpServerInspectResponse result = restClient.post()
                    .uri("/api/v1/mcp/inspect")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new McpInspectUrlRequest(config.getUrl()))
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

    @Transactional(readOnly = true)
    public McpServerInternalListResponse listEnabledByUserId(Long userId) {
        List<McpServerInternalListResponse.McpServerInternalItem> servers = repository
                .findAllByUserIdAndEnabledTrueOrderByCreatedAtAsc(userId)
                .stream()
                .map(c -> new McpServerInternalListResponse.McpServerInternalItem(
                        c.getId().toString().replace("-", ""), c.getName(), c.getUrl(), c.isRequiresAuth()))
                .toList();
        return new McpServerInternalListResponse(servers);
    }

    private McpServerResponse toResponse(McpServerConfig config) {
        return new McpServerResponse(
                config.getId(),
                config.getName(),
                config.getUrl(),
                config.isEnabled(),
                config.isRequiresAuth(),
                config.getCreatedAt()
        );
    }
}

package org.jim.aichatservice.mcp;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface McpServerConfigRepository extends JpaRepository<McpServerConfig, UUID> {

    List<McpServerConfig> findAllByUserIdOrderByCreatedAtAsc(Long userId);

    List<McpServerConfig> findAllByUserIdAndEnabledTrueOrderByCreatedAtAsc(Long userId);

    Optional<McpServerConfig> findByIdAndUserId(UUID id, Long userId);

    Optional<McpServerConfig> findByUserIdAndName(Long userId, String name);

    boolean existsByUserIdAndName(Long userId, String name);
}

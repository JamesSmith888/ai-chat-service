package org.jim.aichatservice.memory;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.memory.dto.*;
import org.jim.aichatservice.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Core memory service.
 *
 * <p>Implements upsert, get, search (semantic / keyword / recency), delete, and clear.
 * All methods enforce the per-user isolation through the {@code userId} parameter.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MemoryService {

    /** Hard caps per type to prevent unbounded growth. */
    private static final int MAX_NOTES      = 500;
    private static final int MAX_EPISODIC   = 200;
    private static final int MAX_PROCEDURAL = 50;

    private final UserMemoryRepository repository;

    // ── PUT (upsert) ─────────────────────────────────────────────────────────

    @Transactional
    public MemoryResponse put(Long userId, MemoryPutRequest req) {
        if (req.value() == null || req.value().isEmpty()) {
            throw new BadRequestException("Memory value must not be empty");
        }

        // Check capacity for insert-mode types
        enforceCapacity(userId, req.memoryType());

        Optional<UserMemory> existing = repository.findByUserIdAndMemoryTypeAndNamespaceAndMemKey(
                userId, req.memoryType(), req.namespace(), req.memKey());

        UserMemory memory;
        if (existing.isPresent()) {
            memory = existing.get();
            memory.setValue(req.value());
            memory.setUpdatedAt(Instant.now());
            if (req.embedding() != null && req.embeddingDims() != null) {
                memory.setEmbedding(toDoubleArray(req.embedding()));
                memory.setEmbeddingDims(req.embeddingDims());
            }
        } else {
            // Load the user reference lazily — we only need the id.
            User userRef = User.builder().id(userId).build();

            memory = UserMemory.builder()
                    .user(userRef)
                    .memoryType(req.memoryType())
                    .namespace(req.namespace())
                    .memKey(req.memKey())
                    .value(req.value())
                    .embedding(req.embedding() != null ? toDoubleArray(req.embedding()) : null)
                    .embeddingDims(req.embeddingDims())
                    .build();
        }
        memory = repository.save(memory);
        log.info("Memory upserted, userId={} type={} key={}", userId, req.memoryType(), req.memKey());
        return toResponse(memory);
    }

    // ── GET ──────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Optional<MemoryResponse> get(Long userId, MemoryGetRequest req) {
        return repository.findByUserIdAndMemoryTypeAndNamespaceAndMemKey(
                        userId, req.memoryType(), req.namespace(), req.memKey())
                .map(this::toResponse);
    }

    // ── SEARCH ───────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public MemoryListResponse search(Long userId, MemorySearchRequest req) {
        List<UserMemory> results = List.of();

        // Tier 1: Vector similarity search (if embedding provided)
        if (req.queryEmbedding() != null && !req.queryEmbedding().isEmpty()
                && req.embeddingDims() != null) {
            String pgArrayLiteral = toPgArrayLiteral(req.queryEmbedding());
            results = repository.findBySemanticSimilarity(
                    userId, req.memoryType(), pgArrayLiteral,
                    req.embeddingDims(), req.limit());
            log.debug("semantic search, userId={} type={} results={}",
                    userId, req.memoryType(), results.size());
        }

        // Tier 2: Keyword ILIKE fallback (if semantic returned nothing)
        if (results.isEmpty() && req.keyword() != null && !req.keyword().isBlank()) {
            results = repository.findByKeywordFallback(
                    userId, req.memoryType(), req.keyword().strip(), req.limit());
            log.debug("keyword search, userId={} type={} keyword='{}' results={}",
                    userId, req.memoryType(), req.keyword(), results.size());
        }

        // Tier 3: Pure recency fallback
        if (results.isEmpty()) {
            results = repository.findRecentByType(userId, req.memoryType(), req.limit());
            log.debug("recency search, userId={} type={} results={}",
                    userId, req.memoryType(), results.size());
        }

        return new MemoryListResponse(results.stream().map(this::toResponse).toList());
    }

    // ── LIST BY TYPE (user-facing) ───────────────────────────────────────────

    @Transactional(readOnly = true)
    public MemoryListResponse listByType(Long userId, String memoryType) {
        List<UserMemory> memories = repository
                .findAllByUserIdAndMemoryTypeOrderByUpdatedAtDesc(userId, memoryType);
        return new MemoryListResponse(memories.stream().map(this::toResponse).toList());
    }

    @Transactional(readOnly = true)
    public MemoryListResponse listAll(Long userId) {
        // Fetch each type and combine — no cross-type ordering guarantee by design.
        List<String> types = List.of("profile", "note", "episodic", "procedural", "summary");
        List<MemoryResponse> all = types.stream()
                .flatMap(t -> repository
                        .findAllByUserIdAndMemoryTypeOrderByUpdatedAtDesc(userId, t)
                        .stream().map(this::toResponse))
                .collect(Collectors.toList());
        return new MemoryListResponse(all);
    }

    // ── DELETE (internal) ─────────────────────────────────────────────────────

    @Transactional
    public void delete(Long userId, MemoryDeleteRequest req) {
        repository.deleteByUserIdAndMemoryTypeAndNamespaceAndMemKey(
                userId, req.memoryType(), req.namespace(), req.memKey());
        log.info("Memory deleted, userId={} type={} key={}", userId, req.memoryType(), req.memKey());
    }

    // ── DELETE BY ID (user-facing) ────────────────────────────────────────────

    @Transactional
    public void deleteById(Long userId, UUID memoryId) {
        UserMemory memory = repository.findById(memoryId)
                .filter(m -> m.getUser().getId().equals(userId))
                .orElseThrow(() -> new BadRequestException("Memory not found"));
        repository.delete(memory);
        log.info("Memory deleted by id, userId={} id={}", userId, memoryId);
    }

    // ── CLEAR ALL (user-facing + account deletion) ────────────────────────────

    @Transactional
    public void clearAll(Long userId) {
        repository.deleteAllByUserId(userId);
        log.info("All memories cleared, userId={}", userId);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void enforceCapacity(Long userId, String memoryType) {
        int cap = switch (memoryType) {
            case "note"       -> MAX_NOTES;
            case "episodic"   -> MAX_EPISODIC;
            case "procedural" -> MAX_PROCEDURAL;
            default           -> Integer.MAX_VALUE; // profile & summary have natural keys
        };
        if (cap < Integer.MAX_VALUE) {
            long count = repository.countByUserIdAndMemoryType(userId, memoryType);
            if (count >= cap) {
                // Evict the oldest entry so we don't exceed the cap.
                List<UserMemory> oldest = repository.findRecentByType(userId, memoryType, (int) count);
                if (!oldest.isEmpty()) {
                    repository.delete(oldest.get(oldest.size() - 1));
                    log.info("Memory capacity eviction, userId={} type={} cap={}", userId, memoryType, cap);
                }
            }
        }
    }

    private MemoryResponse toResponse(UserMemory m) {
        return new MemoryResponse(
                m.getId(),
                m.getMemoryType(),
                m.getNamespace(),
                m.getMemKey(),
                m.getValue(),
                m.getCreatedAt(),
                m.getUpdatedAt()
        );
    }

    private static double[] toDoubleArray(List<Double> list) {
        double[] arr = new double[list.size()];
        for (int i = 0; i < list.size(); i++) {
            arr[i] = list.get(i);
        }
        return arr;
    }

    /**
     * Convert a List&lt;Double&gt; to a PostgreSQL array literal suitable for
     * a native query parameter, e.g. {@code {0.1,0.2,0.3}}.
     */
    private static String toPgArrayLiteral(List<Double> vec) {
        return "{" + vec.stream()
                .map(d -> Double.toString(d))
                .collect(Collectors.joining(",")) + "}";
    }
}

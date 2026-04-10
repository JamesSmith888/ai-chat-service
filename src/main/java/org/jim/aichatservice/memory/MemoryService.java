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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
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

    @Transactional(timeout = 30)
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
                    userId, req.memoryType(), escapeLikeKeyword(req.keyword().strip()), req.limit());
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

    // ── BATCH RETRIEVE (internal — Python agent) ─────────────────────────────

    /**
     * Retrieve all 5 memory groups in parallel.
     *
     * <p>Each query runs as an independent virtual-thread task via
     * {@link CompletableFuture#supplyAsync} so DB I/O is fully concurrent.
     * No {@code @Transactional} — each query opens its own short-lived
     * read connection from the pool (all are SELECT-only).</p>
     */
    public MemoryBatchRetrieveResponse batchRetrieve(Long userId, MemoryBatchRetrieveRequest req) {
        // Fire all queries concurrently
        var profileF = CompletableFuture.supplyAsync(() ->
                repository.findAllByUserIdAndMemoryTypeOrderByUpdatedAtDesc(userId, "profile")
                        .stream().map(this::toResponse).toList());

        var notesF = CompletableFuture.supplyAsync(() ->
                searchByStrategy(userId, "note", req.queryEmbedding(), req.embeddingDims(),
                        req.keyword(), req.notesLimit()));

        var episodicF = CompletableFuture.supplyAsync(() ->
                searchByStrategy(userId, "episodic", req.queryEmbedding(), req.embeddingDims(),
                        req.keyword(), req.episodicLimit()));

        var proceduralF = CompletableFuture.supplyAsync(() ->
                searchByStrategy(userId, "procedural", null, null,
                        null, req.proceduralLimit()));

        var summaryF = CompletableFuture.supplyAsync(() -> {
            if (req.threadId() != null && !req.threadId().isBlank()) {
                return repository.findByUserIdAndMemoryTypeAndNamespaceAndMemKey(
                                userId, "summary", req.threadId(), "summary")
                        .map(this::toResponse)
                        .orElse(null);
            }
            return null;
        });

        // Await all with a hard timeout: if any DB query hangs we fail fast
        // rather than pinning a request thread indefinitely.
        try {
            CompletableFuture.allOf(profileF, notesF, episodicF, proceduralF, summaryF)
                    .orTimeout(10, TimeUnit.SECONDS)
                    .join();
        } catch (java.util.concurrent.CompletionException ce) {
            Throwable cause = ce.getCause();
            if (cause instanceof TimeoutException) {
                log.error("batch retrieve timed out after 10 s, userId={}", userId);
            }
            throw ce;
        }

        List<MemoryResponse> profile    = profileF.join();
        List<MemoryResponse> notes      = notesF.join();
        List<MemoryResponse> episodic   = episodicF.join();
        List<MemoryResponse> procedural = proceduralF.join();
        MemoryResponse       summary    = summaryF.join();

        log.debug("batch retrieve, userId={} profile={} notes={} episodic={} procedural={} hasSummary={}",
                userId, profile.size(), notes.size(), episodic.size(), procedural.size(), summary != null);

        return new MemoryBatchRetrieveResponse(profile, notes, episodic, procedural, summary);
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

    @Transactional(timeout = 30)
    public void delete(Long userId, MemoryDeleteRequest req) {
        repository.deleteByUserIdAndMemoryTypeAndNamespaceAndMemKey(
                userId, req.memoryType(), req.namespace(), req.memKey());
        log.info("Memory deleted, userId={} type={} key={}", userId, req.memoryType(), req.memKey());
    }

    // ── DELETE BY ID (user-facing) ────────────────────────────────────────────

    @Transactional(timeout = 30)
    public void deleteById(Long userId, UUID memoryId) {
        UserMemory memory = repository.findById(memoryId)
                .filter(m -> m.getUser().getId().equals(userId))
                .orElseThrow(() -> new BadRequestException("Memory not found"));
        repository.delete(memory);
        log.info("Memory deleted by id, userId={} id={}", userId, memoryId);
    }

    // ── CLEAR ALL (user-facing + account deletion) ────────────────────────────

    @Transactional(timeout = 30)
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
                // Evict the single oldest entry (ORDER BY created_at ASC LIMIT 1),
                // avoiding the previous O(n) load-all-then-delete-last approach.
                repository.findOldestByUserIdAndMemoryType(userId, memoryType)
                        .ifPresent(oldest -> {
                            repository.delete(oldest);
                            log.info("Memory capacity eviction, userId={} type={} cap={}",
                                    userId, memoryType, cap);
                        });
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
     * Reusable 3-tier search strategy: semantic → keyword → recency.
     * Used by both {@link #search} and {@link #batchRetrieve}.
     */
    private List<MemoryResponse> searchByStrategy(
            Long userId, String memoryType,
            List<Double> queryEmbedding, Integer embeddingDims,
            String keyword, int limit) {

        List<UserMemory> results = List.of();

        // Tier 1: Vector similarity
        if (queryEmbedding != null && !queryEmbedding.isEmpty() && embeddingDims != null) {
            String pgArrayLiteral = toPgArrayLiteral(queryEmbedding);
            results = repository.findBySemanticSimilarity(
                    userId, memoryType, pgArrayLiteral, embeddingDims, limit);
        }

        // Tier 2: Keyword ILIKE fallback
        if (results.isEmpty() && keyword != null && !keyword.isBlank()) {
            results = repository.findByKeywordFallback(
                    userId, memoryType, escapeLikeKeyword(keyword.strip()), limit);
        }

        // Tier 3: Recency fallback
        if (results.isEmpty()) {
            results = repository.findRecentByType(userId, memoryType, limit);
        }

        return results.stream().map(this::toResponse).toList();
    }

    /**
     * Convert a {@code List<Double>} to a PostgreSQL array literal suitable for
     * a native query parameter, e.g. {@code {0.1,0.2,0.3}}.
     *
     * <p>Only finite IEEE 754 values are accepted.  {@code Infinity}, {@code -Infinity},
     * and {@code NaN} are rejected with an {@link IllegalArgumentException} because
     * {@link Double#toString} renders them as bare identifiers ({@code "Infinity"} etc.)
     * which PostgreSQL interprets as column references inside a native-query context,
     * creating a potential SQL-injection vector through the embedding pipeline.</p>
     */
    private static String toPgArrayLiteral(List<Double> vec) {
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < vec.size(); i++) {
            double d = vec.get(i);
            if (!Double.isFinite(d)) {
                throw new IllegalArgumentException(
                        "Embedding vector contains a non-finite value at index " + i + ": " + d);
            }
            if (i > 0) sb.append(',');
            sb.append(d);
        }
        sb.append('}');
        return sb.toString();
    }

    /**
     * Escape special PostgreSQL ILIKE pattern characters in a user-supplied keyword
     * so the string is matched literally rather than as a wildcard pattern.
     *
     * <p>Characters escaped: {@code \} (backslash, must be first), {@code %}, {@code _}.</p>
     */
    static String escapeLikeKeyword(String keyword) {
        return keyword
                .replace("\\", "\\\\")  // backslash first
                .replace("%",  "\\%")
                .replace("_",  "\\_");
    }
}

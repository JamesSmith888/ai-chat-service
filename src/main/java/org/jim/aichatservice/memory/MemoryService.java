package org.jim.aichatservice.memory;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.common.util.SqlUtils;
import org.jim.aichatservice.memory.dto.*;
import org.jim.aichatservice.user.User;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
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

    /** Max profile entries in batch-retrieve (defence-in-depth). */
    private static final int PROFILE_BATCH_LIMIT = 20;

    private final UserMemoryRepository repository;
    private final ExecutorService memoryQueryExecutor;

    /**
     * Limits concurrent {@link #batchRetrieve} calls.  Each batch fires 5
     * parallel DB queries on {@code memoryQueryExecutor}; with HikariCP
     * {@code maximum-pool-size=10}, allowing more than 2 concurrent batches
     * risks exhausting the connection pool and causing deadlock/timeouts.
     */
    private final Semaphore batchRetrieveSemaphore = new Semaphore(2);

    // ── PUT (upsert) ─────────────────────────────────────────────────────────

    /**
     * Maximum serialised byte length for a single memory value.
     * Matches the Python-side validation in save_memory tool (2000 chars).
     * Prevents malicious or runaway content from bloating the DB, causing
     * OOM in batch-retrieve, or slowing replication.
     */
    private static final int MAX_VALUE_SERIALIZED_BYTES = 10_000;

    @Transactional(timeout = 30)
    public MemoryResponse put(Long userId, MemoryPutRequest req) {
        if (req.value() == null || req.value().isEmpty()) {
            throw new BadRequestException("Memory value must not be empty");
        }

        // Guard against oversized values before any DB interaction.
        // Serialize to a rough string approximation and check length — exact
        // byte size varies by charset but this is a conservative upper bound.
        String valueSerialized = req.value().toString();
        if (valueSerialized.length() > MAX_VALUE_SERIALIZED_BYTES) {
            throw new BadRequestException(
                    "Memory value exceeds maximum allowed size of "
                    + MAX_VALUE_SERIALIZED_BYTES + " characters");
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
        // Delegate to the reusable 4-tier strategy used by batchRetrieve.
        List<MemoryResponse> results = searchByStrategy(
                userId,
                req.memoryType(),
                req.queryEmbedding(),
                req.embeddingDims(),
                req.keyword(),
                req.limit());
        return new MemoryListResponse(results);
    }

    // ── BATCH RETRIEVE (internal — Python agent) ─────────────────────────────

    /**
     * Retrieve all 5 memory groups in parallel.
     *
     * <p>Each query runs on the dedicated {@code memoryQueryExecutor} thread pool
     * (bounded, 8 platform threads) so DB I/O is concurrent without risking the
     * unbounded compensating-thread creation inherent to
     * {@link java.util.concurrent.ForkJoinPool#commonPool() ForkJoinPool.commonPool()}.
     * No {@code @Transactional} — each query opens its own short-lived
     * read connection from the pool (all are SELECT-only).</p>
     */
    public MemoryBatchRetrieveResponse batchRetrieve(Long userId, MemoryBatchRetrieveRequest req) {
        // Guard: limit concurrency to avoid exhausting the HikariCP pool
        // (each batch fires 5 parallel queries, pool has 10 connections).
        boolean acquired;
        try {
            acquired = batchRetrieveSemaphore.tryAcquire(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("batchRetrieve interrupted while waiting for semaphore, userId={}", userId);
            return new MemoryBatchRetrieveResponse(List.of(), List.of(), List.of(), List.of(), null);
        }
        if (!acquired) {
            log.warn("batchRetrieve semaphore timeout — too many concurrent batches, userId={}", userId);
            return new MemoryBatchRetrieveResponse(List.of(), List.of(), List.of(), List.of(), null);
        }
        try {
            return doBatchRetrieve(userId, req);
        } finally {
            batchRetrieveSemaphore.release();
        }
    }

    private MemoryBatchRetrieveResponse doBatchRetrieve(Long userId, MemoryBatchRetrieveRequest req) {
        // Fire all queries concurrently on the dedicated bounded executor.
        var profileF = CompletableFuture.supplyAsync(() ->
                repository.findRecentByType(userId, "profile", PROFILE_BATCH_LIMIT)
                        .stream().map(this::toResponse).toList(),
                memoryQueryExecutor);

        var notesF = CompletableFuture.supplyAsync(() ->
                searchByStrategy(userId, "note", req.queryEmbedding(), req.embeddingDims(),
                        req.keyword(), req.notesLimit()),
                memoryQueryExecutor);

        var episodicF = CompletableFuture.supplyAsync(() ->
                searchByStrategy(userId, "episodic", req.queryEmbedding(), req.embeddingDims(),
                        req.keyword(), req.episodicLimit()),
                memoryQueryExecutor);

        var proceduralF = CompletableFuture.supplyAsync(() ->
                searchByStrategy(userId, "procedural", null, null,
                        null, req.proceduralLimit()),
                memoryQueryExecutor);

        var summaryF = CompletableFuture.supplyAsync(() -> {
            if (req.threadId() != null && !req.threadId().isBlank()) {
                return repository.findByUserIdAndMemoryTypeAndNamespaceAndMemKey(
                                userId, "summary", req.threadId(), "summary")
                        .map(this::toResponse)
                        .orElse(null);
            }
            return null;
        }, memoryQueryExecutor);

        // Await all with a hard timeout: if any DB query hangs we return
        // partial results rather than failing the entire batch — memory context
        // is "nice to have" and should never block the main conversation flow.
        try {
            CompletableFuture.allOf(profileF, notesF, episodicF, proceduralF, summaryF)
                    .orTimeout(10, TimeUnit.SECONDS)
                    .join();
        } catch (java.util.concurrent.CompletionException ce) {
            Throwable cause = ce.getCause();
            if (cause instanceof TimeoutException) {
                log.error("batch retrieve timed out after 10 s, userId={} — returning partial results", userId);
            } else {
                log.error("batch retrieve failed, userId={} — returning partial results", userId, ce);
            }
            // Cancel outstanding sub-futures so their threads release DB connections.
            profileF.cancel(true);
            notesF.cancel(true);
            episodicF.cancel(true);
            proceduralF.cancel(true);
            summaryF.cancel(true);
        }

        // Harvest completed results; timed-out / failed futures yield empty defaults.
        List<MemoryResponse> profile    = safeGet(profileF, List.of());
        List<MemoryResponse> notes      = safeGet(notesF, List.of());
        List<MemoryResponse> episodic   = safeGet(episodicF, List.of());
        List<MemoryResponse> procedural = safeGet(proceduralF, List.of());
        MemoryResponse       summary    = safeGet(summaryF, null);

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
     * Safely extract the result of a {@link CompletableFuture}, returning a
     * default value if the future was cancelled, timed out, or failed.
     */
    private static <T> T safeGet(CompletableFuture<T> future, T defaultValue) {
        if (!future.isDone() || future.isCancelled() || future.isCompletedExceptionally()) {
            return defaultValue;
        }
        return future.join();
    }

    /**
     * Reusable 4-tier search strategy: semantic → FTS → ILIKE → recency.
     *
     * <ul>
     *   <li>Tier 1 – Vector cosine similarity (requires embedding columns to be
     *       populated by the Python embeddings pipeline).</li>
     *   <li>Tier 2 – PostgreSQL full-text search via the {@code search_vector}
     *       tsvector column (V23 migration).  Uses {@code plainto_tsquery('simple')}
     *       so it handles both English tokens and individual CJK characters.
     *       Results are ranked by {@code ts_rank()}.</li>
     *   <li>Tier 3 – ILIKE {@code '%keyword%'} fallback for rows where the V23
     *       backfill has not yet run or where the tsquery matches nothing
     *       (e.g. single stopword queries).</li>
     *   <li>Tier 4 – Pure recency: most-recently-updated rows of the type.</li>
     * </ul>
     *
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
            log.debug("vector search, userId={} type={} results={}",
                    userId, memoryType, results.size());
        }

        // Tier 2: Full-text search (GIN index, ts_rank ordering).
        // Guard against a missing search_vector column: if V23 migration was
        // recorded in Flyway's schema_history but the DDL never committed
        // (e.g. pooler rollback or schema mismatch), catch the error and fall
        // through to the ILIKE fallback so the service stays operational.
        if (results.isEmpty() && keyword != null && !keyword.isBlank()) {
            try {
                results = repository.findByFts(userId, memoryType, keyword.strip(), limit);
                log.debug("fts search, userId={} type={} keyword='{}' results={}",
                        userId, memoryType, keyword, results.size());
            } catch (InvalidDataAccessResourceUsageException e) {
                log.warn("fts search unavailable (search_vector column missing?), skipping to ILIKE — {}",
                        e.getMostSpecificCause().getMessage());
            }
        }

        // Tier 3: ILIKE fallback (handles rows without search_vector, stopwords, etc.)
        if (results.isEmpty() && keyword != null && !keyword.isBlank()) {
            results = repository.findByKeywordFallback(
                    userId, memoryType, SqlUtils.escapeLikeKeyword(keyword.strip()), limit);
            log.debug("ilike fallback, userId={} type={} keyword='{}' results={}",
                    userId, memoryType, keyword, results.size());
        }

        // Tier 4: Recency fallback
        if (results.isEmpty()) {
            results = repository.findRecentByType(userId, memoryType, limit);
            log.debug("recency fallback, userId={} type={} results={}",
                    userId, memoryType, results.size());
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

}

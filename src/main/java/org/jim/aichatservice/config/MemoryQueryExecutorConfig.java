package org.jim.aichatservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Provides a dedicated bounded thread pool for
 * {@link org.jim.aichatservice.memory.MemoryService#batchRetrieve} parallel DB queries.
 *
 * <h3>Why not {@code ForkJoinPool.commonPool()}?</h3>
 * <p>{@code CompletableFuture.supplyAsync(supplier)} without an explicit executor delegates
 * to the common {@link java.util.concurrent.ForkJoinPool}.  ForkJoinPool is designed for
 * CPU-bound fork/join work — when a task <em>blocks</em> (e.g. on JDBC I/O), the pool
 * creates <b>compensating threads</b> to maintain its target parallelism.  Under sustained
 * database load these compensation threads accumulate without bound, each consuming ~1 MB
 * of native stack, until the OS OOM-killer terminates the process (exit code 137 / SIGKILL).</p>
 *
 * <h3>Pool sizing rationale</h3>
 * <p>HikariCP {@code maximum-pool-size} = 10.  Each {@code batchRetrieve} fires 5 parallel
 * queries.  A pool of <b>8 platform threads</b> allows at most ~1.6 concurrent batch
 * operations, leaving 2 DB connections available for transactional writes (PUT/DELETE)
 * and user-facing search.  Additional batch requests queue inside the thread pool rather
 * than spawning new threads.</p>
 */
@Configuration
public class MemoryQueryExecutorConfig {

    @Bean(destroyMethod = "shutdown")
    public ExecutorService memoryQueryExecutor() {
        return Executors.newFixedThreadPool(8, Thread.ofPlatform()
                .name("mem-query-", 0)
                .daemon(true)
                .factory());
    }
}

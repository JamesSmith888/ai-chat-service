# 编码规范

## 包结构

领域驱动，每个业务域独立一个包，同一域内包含实体、Repository、Service、Controller：

```
org.jim.aichatservice.<domain>/
  <Domain>.java            # JPA 实体
  <Domain>Repository.java  # Spring Data Repository
  <Domain>Service.java     # 业务逻辑
  <Domain>Controller.java  # REST 控制器
  dto/                     # 请求/响应 DTO
```

## REST 规范

- 所有端点使用版本前缀：`/api/v1/...`
- 使用 `@RestController` + `@RequestMapping("/api/v1/<domain>")`
- **默认使用 POST 请求**；仅幂等查询类接口可使用 GET，其余 PUT/DELETE/PATCH 均不使用
- **所有请求参数必须封装为 Request 对象**，禁止在方法签名中直接使用 `@RequestParam` 传散参数
- **所有响应必须封装为 Response 对象**，再包裹进 `ApiResponse<T>` 返回

统一响应体：
```java
public record ApiResponse<T>(T data, String error, Instant timestamp) {
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(data, null, Instant.now());
    }
    public static <T> ApiResponse<T> error(String message) {
        return new ApiResponse<>(null, message, Instant.now());
    }
}
```

- HTTP 200 成功，201 创建成功，4xx 客户端错误，5xx 服务端错误

## Controller 代码规范

```java
@Slf4j
@RestController
@RequestMapping("/api/v1/<domain>")
@RequiredArgsConstructor
public class XxxController {

    private final XxxService xxxService;

    @PostMapping("/action")
    public ResponseEntity<ApiResponse<XxxResponse>> action(
            @RequestBody @Valid XxxRequest request) {
        XxxResponse response = xxxService.action(request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
```

规则：
1. 注解顺序：`@Slf4j` → `@RestController` → `@RequestMapping` → `@RequiredArgsConstructor`
2. 依赖注入仅通过构造器（Lombok `@RequiredArgsConstructor`），**禁止** `@Autowired` 字段注入
3. 每个方法只做一件事：调用 Service → 包裹响应 → 返回
4. 方法体**禁止出现业务逻辑**（条件判断、数据转换等），全部下沉到 Service
5. 每个请求对应独立 `XxxRequest`，每个响应对应独立 `XxxResponse`
6. DTO 统一放在域包下的 `dto/` 子包

## 数据库迁移

- 所有 Schema 变更必须通过 Flyway 脚本管理，命名：`V{版本}__{描述}.sql`
- `spring.jpa.hibernate.ddl-auto` 生产和开发环境均设置为 `validate`，Hibernate 只做校验
- **禁止**通过 JPA 自动建表

## 错误处理

使用 `@RestControllerAdvice` 全局统一处理，**禁止**将堆栈信息暴露给客户端：

```java
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ConversationNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(ConversationNotFoundException ex) {
        log.warn("Conversation not found: {}", ex.getConversationId());
        return ResponseEntity.status(404).body(ApiResponse.error("Conversation not found"));
    }
}
```

## 日志规范

使用 SLF4J + Logback，日志内容使用**英文**，不含特殊符号或 emoji：

```java
log.info("Message saved, conversationId={} messageId={}", conversationId, messageId);
log.warn("JWT validation failed, reason={}", reason);
log.error("Database operation failed, operation={}", operation, ex);
```

**禁止**在日志中输出完整 JWT 或用户密码。

## 测试要求

- 每个 Service 方法必须有 JUnit 5 + Mockito **单元测试**（`@Tag("unit")`）
- 每个 REST 端点必须有集成测试（`@SpringBootTest` + Testcontainers PostgreSQL，`@Tag("integration")`）
- 运行 `./mvnw test` 全部通过后方可提交

## 嵌套 AGENTS.md 规范

本项目遵循 [agents.md](https://agents.md/) 开放格式：
- **文件名固定为 `AGENTS.md`**，禁止使用其他名称
- 嵌套文件只写该层级的补充规范，不重复父级内容
- 内容使用**中文**，与项目主文档语言一致
- 当前已有的嵌套文档：

| 路径 | 作用 |
|---|---|
| `src/main/java/org/jim/aichatservice/AGENTS.md` | Controller 层统一代码格式规范 |

## Git 提交规范

英文，祈使语气：

```
add conversation history endpoint GET /api/v1/conversations/{id}/messages
fix jwt refresh token expiry not persisted to database
add flyway migration V4 for message metadata column
```

---

## 数据库与原子操作

### 路径遍历防护

所有接受文件名参数的内部端点（如 `UserSkillInternalController`）必须调用 `validateFilename()` 拒绝包含 `..`、`/`、`\`、`\0` 字符的输入，防止目录穿越攻击。

### SQL 关键词搜索安全

所有向 `ILIKE` / `LIKE` 传递用户输入的查询必须先通过 `escapeLikeKeyword()` 转义 `\`、`%`、`_`，并在 JPQL/原生查询中加 `ESCAPE '\\'`，防止通配符注入导致全表扫描。`MarketplaceService` 中的 `escapeLikePattern()` 静态方法（等价于 `MemoryService.escapeLikeKeyword()`）已被 `listItems()` 在传参前调用，`MarketplaceItemRepository.findByFilters` 的所有 LIKE 子句均已加 `ESCAPE '\\'`。**新增任何接受自由文本关键词的搜索端点时必须遵循同一模式**。

### 并发写操作使用原子查询

计数器递增（如匿名配额 `message_count`）和评分写操作必须使用 `@Modifying` 原生 `UPDATE ... SET count = count + 1` 或 `INSERT ... ON CONFLICT DO UPDATE`，禁止 read-modify-write 模式（存在竞态条件）。

### 内存容量清理使用 O(1) 查询

`enforceCapacity()` 等容量管理方法应使用 `findOldestBy...OrderByCreatedAtAsc LIMIT 1` 删除最旧记录，禁止加载全量列表再取末位（O(N) 内存开销）。

### Marketplace installCount 原子递减

`MarketplaceItemRepository.decrementInstallCount()` 改为 `UPDATE ... SET count = count - 1 WHERE id = :id AND count > 0`（返回 `int`），防止计数下溢到负数。调用方（`MarketplaceService.uninstall()`、`UserSkillService.delete()`）检查返回值为 0 时记录 WARN 日志，帮助诊断计数器不一致问题。

---

## Skills ↔ Marketplace 双向清理

`UserSkillService.delete()` 在删除 `user_skills` 记录后，必须通过 `MarketplaceItemRepository.findByItemTypeAndName("SKILL", name)` 查找对应 marketplace item，若该用户存在 `marketplace_installs` 记录则一并删除并 `decrementInstallCount()`。此路径直接注入 `MarketplaceItemRepository` + `MarketplaceInstallRepository`（不通过 `MarketplaceService`），避免循环 Bean 依赖。

反向路径（`MarketplaceService.uninstall()`）**必须使用原子删除**：调用 `installRepository.deleteAndCountByUserIdAndItemId(userId, itemId)` 替代 `existsBy + deleteBy` 两步操作，仅当返回值 > 0 时才 `decrementInstallCount()`，防止并发 uninstall 请求双重递减导致计数变为负数。

## Skills N+1 查询禁止

`UserSkillService.listByUser()` 和 `listEnabledByUserId()` 使用 `batchLoadFileResponses()` / `findAllBySkillIdIn()` 批量加载所有 skill 文件，禁止在 `stream().map()` 内部逐个调用 `fileRepository.findAllBySkillIdOrderByFilenameAsc()`。Python Agent 在每次聊天请求时调用 `listEnabledByUserId`，N+1 查询会线性累积 DB 延迟。新增类似"加载 parent → 为每个 parent 查询 children"的场景时必须使用 IN 批量查询 + 内存分组。

## Memory 全文检索（FTS）

`V23__add_memory_fts.sql` 在 `user_memories` 表上添加 `search_vector tsvector` 列（`to_tsvector('simple', value::text)` 填充，GIN 索引）及 BEFORE INSERT/UPDATE 触发器 `trig_user_memories_fts` 保持自动更新。

`UserMemoryRepository.findByFts()` 通过 `@@ plainto_tsquery('simple', :keyword)` 过滤并以 `ts_rank()` 降序排列，返回 `List<UserMemory>`。`MemoryService.searchByStrategy()` 已升级为**四层检索策略**：Tier1=向量余弦相似度 → Tier2=FTS（`findByFts`） → Tier3=ILIKE（`findByKeywordFallback`） → Tier4=最近记忆（`findRecent`）。`search()` 方法完全委托给 `searchByStrategy()`，不再含重复逻辑。

FTS 使用 `simple` 配置（不依赖外部扩展），对 CJK 字符按单字分词，无需额外 PostgreSQL 插件。**禁止**在 `findByFts` 查询中对 `value::text` 做 `ILIKE` 后处理——FTS 已足够精确，混合 ILIKE 会绕过 GIN 索引退化为顺序扫描。

## MemoryService batchRetrieve

### 部分结果降级

当 5 路并发 DB 查询中任一路超时或异常时，不再抛出 `CompletionException` 导致整个 batch 失败——改为取消未完成的 Future、日志记录后返回已完成的部分结果（未完成路返回空列表/null）。`safeGet(future, default)` 辅助方法对 cancelled/failed/incomplete 的 Future 返回默认值。

### 专用线程池（OOM 防护）

`MemoryService.batchRetrieve()` 的 5 路 `CompletableFuture.supplyAsync()` 必须传入 `memoryQueryExecutor` Bean（`MemoryQueryExecutorConfig`，8 线程固定池，`Thread.ofPlatform().daemon(true)`），**禁止**使用 `ForkJoinPool.commonPool()`（默认行为）。

根因：`commonPool` 在任务阻塞于 JDBC I/O 时创建**无界补偿线程**（每线程 ~1MB 栈），持续负载下线程数爆炸，最终触发 OS OOM-Killer（exit code 137）。线程池大小 8 与 HikariCP `maximum-pool-size=10` 协调——允许 ≤2 个并发 batch-retrieve（2 × 5 = 10）同时保留 2 个连接给事务写操作。profile 查询使用 `findRecentByType(userId, "profile", PROFILE_BATCH_LIMIT=20)` 加入 LIMIT 防护。新增 `CompletableFuture.supplyAsync()` 调用时必须显式传入 `Executor` 参数。

## Skill 激活指标

`V24__add_skill_metrics.sql` 为 `user_skills` 表新增 `activation_count INTEGER NOT NULL DEFAULT 0` 和 `last_activated_at TIMESTAMPTZ`，并建部分索引 `idx_user_skills_last_activated`（`user_id, last_activated_at DESC`）。

`UserSkillRepository.incrementActivationCount(UUID id, Instant now)` 使用 `@Modifying` JPQL 原子递增（不使用 read-modify-write）。`UserSkillService.recordActivation(Long userId, String skillName)` 查找后调用原子递增，skill 不存在时静默 no-op。

**Python 侧**通过 `POST /api/v1/skills/internal/activate`（`SkillActivateRequest { skillName }` body，内部 JWT 鉴权）触发，endpoint 在 `UserSkillInternalController`；Python `user_client.record_activation(user_id, skill_name)` 作为 fire-and-forget 任务在 `activate_skill` 工具完成后调用，错误静默吞噬（非致命）。匿名用户跳过。

## 性能索引（V25）

`V25__add_performance_indexes.sql` 补充三个缺失索引：
1. `idx_user_memories_user_type`（`user_id, memory_type`）——覆盖 `MemoryService.searchByStrategy()` Tier3 ILIKE 回退查询，消除全表 `user_id` 扫描
2. `idx_marketplace_items_featured_type_status`（`featured, item_type, status WHERE status='ACTIVE'`）——覆盖 Marketplace 首页精选查询
3. `idx_anonymous_quotas_created_at`（`created_at`）——支持 `AnonymousQuotaCleanupScheduler` 的 DELETE TTL 查询避免顺序扫描

## SubscriptionExecutor 重试

调用 Python Agent 生成推送内容时加入指数退避重试（最多 3 次，BASE_DELAY_MS=2000，2s→4s）。区分永久错误（4xx 非 429）和瞬态错误（5xx、429、网络异常）——永久错误立即终止，瞬态错误继续重试。实际 HTTP 调用封装在私有 `_executeOnce(sub, userId)` 方法中。

## AnonymousQuotaCleanupScheduler

`quota/AnonymousQuotaCleanupScheduler` 每日 02:30 UTC 执行，删除创建时间超过 TTL_DAYS（90 天）的匿名配额记录。`AnonymousQuotaRepository.deleteOlderThan(Instant cutoff)` 使用 `@Modifying @Query("DELETE FROM anonymous_quotas WHERE created_at < :cutoff")` 原子批量删除。调度任务有 60s 事务超时保护，异常静默吞噬（不影响服务正常运行）。`@EnableScheduling` 已在主 Application 类启用。

## JVM 堆大小限制 / 部署模式

**红线**：`mvn spring-boot:run` **仅供本地开发**，禁止在公网测试环境或生产环境使用。生产/测试必须用 `java -jar target/ai-chat-service-*.jar` 启动 + 进程守护（systemd / docker），并通过 `JAVA_TOOL_OPTIONS` 控制堆上限。

**`mvn spring-boot:run` 的 fork-mode 陷阱**：spring-boot-maven-plugin 把 `<jvmArguments>` 视为 fork-only 参数——一旦设置，会强制 spawn 一个**子 JVM** 运行 Boot 应用，而 Maven **父 JVM 仍以默认 ergonomic `-Xmx`（≈ 物理内存 1/4）常驻**。在小型公网测试机上整体 RSS 约为父+子之和（~800MB+），可在数小时内被 cgroup / Linux OOM-Killer SIGKILL（exit 137，无 hprof）。**生产事故**：2026-04-29 在 `pom.xml` 加入 `<jvmArguments>-Xmx512m -Xms256m</jvmArguments>` 后部署，9 小时后被 OOM-Killer 杀掉。修复：`pom.xml` 的 `spring-boot-maven-plugin` 不再设置 `<jvmArguments>`；防 OOM 完全由部署侧承担。

**生产 / 公网测试环境部署清单（必须三件套）**：

1. **构建 jar**：`./mvnw -DskipTests package` → `target/ai-chat-service-*.jar`
2. **`java -jar` 启动**，必须包含以下 JVM 参数（推荐通过 `JAVA_TOOL_OPTIONS` 注入）：
   - `-Xmx512m -Xms256m`：堆上限与初始堆。
   - `-XX:MaxMetaspaceSize=256m`：防 metaspace 缓慢膨胀。
   - `-XX:+ExitOnOutOfMemoryError`：JVM 内 OOM 立刻退出（配合守护拉起）。
   - `-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/var/log/ai-chat-service/`：留 hprof 供事后分析。
3. **进程守护 + cgroup 内存限制**：systemd 单元配 `Restart=always` `RestartSec=10` `MemoryMax=900M`（小于主机物理内存留 buffer）；或 docker 用 `--memory=900m --restart=always`。`MemoryMax` 必须**小于**主机物理内存——这样 OOM 命中本进程而非殃及 PostgreSQL/sshd 等同主机服务。

`.env.example` 中的 `JAVA_TOOL_OPTIONS` 注释示例同步保持上述参数。


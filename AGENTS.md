# AGENTS.md

本文件是 AI 编码 Agent 处理 **ai-chat-service**（Java 业务服务）时的权威入口文档。
开始任何修改前请先阅读本文件及相关 `docs/` 文档。每当架构、技术栈或规范发生变化时，必须同步更新本文件。

---

## 项目概述

本服务是整个 AI 聊天系统的**业务与持久化核心层**，负责：

- 用户注册、登录、JWT 签发与刷新
- 会话（Conversation）和消息（Message）的 CRUD 与持久化
- **匿名用户消息额度的服务端持久化**（按设备 UUID 跟踪，登录后可迁移）
- **用户自定义 Agent Skills 的存储与 CRUD**（`user_skills` 表）
- **用户 API Key 配置的加密存储**（`user_api_configs` 表，AES-256-GCM 加密）
- **用户长期记忆**（`user_memories` 表，float8[] embedding，PL/pgSQL 余弦相似度）
- **订阅推送 / 站内信**（`user_subscriptions` + `push_notification_contents`）
- **扩展市场**（MCP & Skills 官方市场 + 第三方注册表）

> **ai-chat-agent 侧架构备注（2026-04）**：Python 服务新增独立 Evaluator Agent（`app/agent/evaluator.py`），在每个 plan 步骤完成后做 LLM-as-judge 质量验证；所有 `plan_update` SSE 事件统一通过 `_dispatch_plan_update()` 发送，自动过滤内部跟踪字段（`_eval_attempt` 等）。Java / Flutter 侧无接口变更。

---

## 文档索引

详细规范已拆分到 `docs/` 目录，按需查阅：

| 文档 | 内容 |
|------|------|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 技术栈、目录结构、Flyway 迁移版本表（V1–V28）|
| [docs/API_REFERENCE.md](docs/API_REFERENCE.md) | 所有 REST 端点（Auth/Quota/MCP/Skills/ApiConfig/Memory/WebSearch/Subscription/Marketplace）|
| [docs/SECURITY.md](docs/SECURITY.md) | JwtFilter 行为、SecurityConfig 授权规则、AES-256-GCM 加密、内部 JWT |
| [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md) | 包结构、REST 规范、Controller 格式、DB 迁移、错误处理、日志、测试 |

---

## 快速启动

```bash
./mvnw spring-boot:run           # 启动（需要本地 PostgreSQL 或 Docker）
./mvnw test                      # 所有测试
./mvnw test -Dgroups=unit        # 仅单元测试
./mvnw test -Dgroups=integration # 仅集成测试（需要 Docker）
./mvnw package -DskipTests       # 构建 JAR
```

---

## 环境变量

| 变量名 | 必填 | 说明 |
|---|---|---|
| `DB_URL` | 是 | PostgreSQL URL，如 `jdbc:postgresql://localhost:5432/aichat` |
| `DB_USERNAME` | 是 | 数据库用户名 |
| `DB_PASSWORD` | 是 | 数据库密码 |
| `JWT_SECRET` | 是 | JWT 签名密钥（至少 256 位） |
| `JWT_ACCESS_EXPIRY_MINUTES` | 否 | 访问令牌有效期（分钟），默认 15 |
| `JWT_REFRESH_EXPIRY_DAYS` | 否 | 刷新令牌有效期（天），默认 180。滑动窗口模式：每次续签发新 token，活跃用户永不过期；仅修改密码时强制全设备重新登录 |
| `INTERNAL_JWT_SECRET` | 是 | 与 ai-chat-agent 内部通信的共享密钥 |
| `API_KEY_ENCRYPTION_SECRET` | 是 | AES-256-GCM 加密密钥（Base64 32 字节） |

所有环境变量通过 `.env` 文件加载，`.env` 不提交版本控制，提交 `.env.example`。

---

## 关键约束（必须遵守）

1. **所有 Schema 变更**必须通过 Flyway 脚本管理，JPA 只做 `validate`（已从 `update` 迁移完成，所有实体列均有对应 Flyway 脚本 V1–V28 覆盖）。Flyway 已启用（`flyway.enabled=true`），`baseline-on-migrate=true` + `baseline-version=21`：存量非空 DB 在首次启动时自动基线化并仅执行 V22+；新空 DB 顺序执行 V1→最新版
2. **默认 POST**；PUT/DELETE/PATCH/`@RequestParam` 均不使用
3. **所有请求参数封装为 Request 对象**，所有响应封装为 `ApiResponse<T>`
4. **Controller 方法体禁止业务逻辑**，全部下沉到 Service
5. **鉴权在过滤器层统一完成**，Service 层不做鉴权判断
6. **内部端点鉴权**：所有 `*InternalController` 使用 `validateAndExtractUserId(String authHeader)` 从内部 JWT 的 `uid` Claim 中提取 `Long` 型 userId，并返回 401 若 Claim 缺失或签名无效（`extractInternalUserId` 在 `TokenService.java`）。禁止读取 `@RequestHeader("X-User-Id")` 作为身份标识——该 Header 可被服务内部任意伪造（OWASP A01）。实现模式：① 调用 `validateAndExtractUserId(authHeader)` 获得 userId；② 若返回 `null` 则直接 `return ApiResponse.unauthorized()`；③ 以该 userId 进行业务逻辑。所有 `*InternalController.validateInternalToken(String authHeader)` 的旧接口已废弃，禁止新增调用。注意 `authHeader == null || authHeader.isBlank()` 仍须在 `startsWith("Bearer ")` 前判断以防 NPE。**Java → Python 内部调用（包括 `SubscriptionExecutor`）**：所有 Java 服务主动调用 Python 的场景必须使用 `tokenService.generateInternalTokenForUser(String.valueOf(userId))` 生成带 `uid` Claim 的用户级 JWT，**禁止**使用 `generateInternalServiceToken()`（不含 `uid` Claim，Python 侧 `get_internal_token_uid` 会返回 null 导致 401）。Python 端点通过 `get_internal_token_uid` FastAPI 依赖从 JWT 提取用户 ID
7. **路径遍历防护**：所有接受文件名参数的内部端点（如 `UserSkillInternalController`）必须调用 `validateFilename()` 拒绝包含 `..`、`/`、`\`、`\0` 字符的输入，防止目录穿越攻击
8. **SQL 关键词搜索安全**：所有向 `ILIKE`/`LIKE` 传递用户输入的查询必须先通过 `escapeLikeKeyword()` 转义 `\`、`%`、`_`，并在 JPQL/原生查询中加 `ESCAPE '\\'`，防止通配符注入导致全表扫描。`MarketplaceService` 中的 `escapeLikePattern()` 静态方法（等价于 `MemoryService.escapeLikeKeyword()`）已被 `listItems()` 在传参前调用，`MarketplaceItemRepository.findByFilters` 的所有 LIKE 子句均已加 `ESCAPE '\\'`。**新增任何接受自由文本关键词的搜索端点时必须遵循同一模式**
9. **并发写操作使用原子查询**：计数器递增（如匿名配额 `message_count`）和评分写操作必须使用 `@Modifying` 原生 `UPDATE ... SET count = count + 1` 或 `INSERT ... ON CONFLICT DO UPDATE`，禁止 read-modify-write 模式（存在竞态条件）
10. **内存容量清理使用 O(1) 查询**：`enforceCapacity()` 等容量管理方法应使用 `findOldestBy...OrderByCreatedAtAsc LIMIT 1` 删除最旧记录，禁止加载全量列表再取末位（O(N) 内存开销）
11. **Skills ↔ Marketplace 双向清理**：`UserSkillService.delete()` 在删除 `user_skills` 记录后，必须通过 `MarketplaceItemRepository.findByItemTypeAndName("SKILL", name)` 查找对应 marketplace item，若该用户存在 `marketplace_installs` 记录则一并删除并 `decrementInstallCount()`。此路径直接注入 `MarketplaceItemRepository` + `MarketplaceInstallRepository`（不通过 `MarketplaceService`），避免循环 Bean 依赖。反向路径（`MarketplaceService.uninstall()`）**必须使用原子删除**：调用 `installRepository.deleteAndCountByUserIdAndItemId(userId, itemId)` 替代 `existsBy + deleteBy` 两步操作，仅当返回值 > 0 时才 `decrementInstallCount()`，防止并发 uninstall 请求双重递减导致计数变为负数（约束 #9）。
12. **Skills N+1 查询禁止**：`UserSkillService.listByUser()` 和 `listEnabledByUserId()` 使用 `batchLoadFileResponses()` / `findAllBySkillIdIn()` 批量加载所有 skill 文件，禁止在 `stream().map()` 内部逐个调用 `fileRepository.findAllBySkillIdOrderByFilenameAsc()`。Python Agent 在每次聊天请求时调用 `listEnabledByUserId`，N+1 查询会线性累积 DB 延迟。新增类似"加载 parent → 为每个 parent 查询 children"的场景时必须使用 IN 批量查询 + 内存分组
13. **Memory 全文检索（FTS）**：`V23__add_memory_fts.sql` 在 `user_memories` 表上添加 `search_vector tsvector` 列（`to_tsvector('simple', value::text)` 填充，GIN 索引）及 BEFORE INSERT/UPDATE 触发器 `trig_user_memories_fts` 保持自动更新。`UserMemoryRepository.findByFts()` 通过 `@@ plainto_tsquery('simple', :keyword)` 过滤并以 `ts_rank()` 降序排列，返回 `List<UserMemory>`。`MemoryService.searchByStrategy()` 已升级为**四层检索策略**：Tier1=向量余弦相似度 → Tier2=FTS（`findByFts`） → Tier3=ILIKE（`findByKeywordFallback`） → Tier4=最近记忆（`findRecent`）。`search()` 方法完全委托给 `searchByStrategy()`，不再含重复逻辑。FTS 使用 `simple` 配置（不依赖外部扩展），对 CJK 字符按单字分词，无需额外 PostgreSQL 插件。**禁止**在 `findByFts` 查询中对 `value::text` 做 `ILIKE` 后处理——FTS 已足够精确，混合 ILIKE 会绕过 GIN 索引退化为顺序扫描
13. **Memory 全文检索（FTS）**：`V23__add_memory_fts.sql` 在 `user_memories` 表上添加 `search_vector tsvector` 列（`to_tsvector('simple', value::text)` 填充，GIN 索引）及 BEFORE INSERT/UPDATE 触发器 `trig_user_memories_fts` 保持自动更新。`UserMemoryRepository.findByFts()` 通过 `@@ plainto_tsquery('simple', :keyword)` 过滤并以 `ts_rank()` 降序排列，返回 `List<UserMemory>`。`MemoryService.searchByStrategy()` 已升级为**四层检索策略**：Tier1=向量余弦相似度 → Tier2=FTS（`findByFts`） → Tier3=ILIKE（`findByKeywordFallback`） → Tier4=最近记忆（`findRecent`）。`search()` 方法完全委托给 `searchByStrategy()`，不再含重复逻辑。FTS 使用 `simple` 配置（不依赖外部扩展），对 CJK 字符按单字分词，无需额外 PostgreSQL 插件。**禁止**在 `findByFts` 查询中对 `value::text` 做 `ILIKE` 后处理——FTS 已足够精确，混合 ILIKE 会绕过 GIN 索引退化为顺序扫描

14. **Skill 激活指标**：`V24__add_skill_metrics.sql` 为 `user_skills` 表新增 `activation_count INTEGER NOT NULL DEFAULT 0` 和 `last_activated_at TIMESTAMPTZ`，并建部分索引 `idx_user_skills_last_activated`（`user_id, last_activated_at DESC`）。`UserSkillRepository.incrementActivationCount(UUID id, Instant now)` 使用 `@Modifying` JPQL 原子递增（不使用 read-modify-write，符合约束 #9）。`UserSkillService.recordActivation(Long userId, String skillName)` 查找后调用原子递增，skill 不存在时静默 no-op。**Python 侧**通过 `POST /api/v1/skills/internal/activate`（`SkillActivateRequest { skillName }` body，内部 JWT 鉴权）触发，endpoint 在 `UserSkillInternalController`；Python `user_client.record_activation(user_id, skill_name)` 作为 fire-and-forget 任务在 `activate_skill` 工具完成后调用，错误静默吞噬（非致命）。匿名用户跳过

15. **性能索引（V25）**：`V25__add_performance_indexes.sql` 补充三个缺失索引。① `idx_user_memories_user_type`（`user_id, memory_type`）——覆盖 `MemoryService.searchByStrategy()` Tier3 ILIKE 回退查询，消除全表 `user_id` 扫描；② `idx_marketplace_items_featured_type_status`（`featured, item_type, status WHERE status='ACTIVE'`）——覆盖 Marketplace 首页精选查询；③ `idx_anonymous_quotas_created_at`（`created_at`）——支持 `AnonymousQuotaCleanupScheduler` 的 DELETE TTL 查询避免顺序扫描

16. **MemoryService value 大小限制**（`MemoryService.put()`）：写入前校验 `req.value().toString().length() > MAX_VALUE_SERIALIZED_BYTES`（`MAX_VALUE_SERIALIZED_BYTES=10_000`），超限时抛出 `BadRequestException`。防止恶意或错误的客户端写入超大 blob 撑满 `user_memories` 表行 / embedding 列。Python 侧 `save_memory` 工具同样有 2000 字符的内容安全校验（约束 #23）；Java 侧 10_000 字符兜底为最后防线

17. **SubscriptionExecutor 重试**（`SubscriptionExecutor.java`）：调用 Python Agent 生成推送内容时加入指数退避重试（最多 3 次，BASE_DELAY_MS=2000，2s→4s）。区分永久错误（4xx 非 429）和瞬态错误（5xx、429、网络异常）——永久错误立即终止，瞬态错误继续重试。实际 HTTP 调用封装在私有 `_executeOnce(sub, userId)` 方法中

18. **AnonymousQuotaCleanupScheduler**（`quota/AnonymousQuotaCleanupScheduler.java`）：每日 02:30 UTC 执行，删除创建时间超过 TTL_DAYS（90 天）的匿名配额记录。`AnonymousQuotaRepository.deleteOlderThan(Instant cutoff)` 使用 `@Modifying @Query("DELETE FROM anonymous_quotas WHERE created_at < :cutoff")` 原子批量删除（符合约束 #9）。调度任务有 60s 事务超时保护，异常静默吞噬（不影响服务正常运行）。`@EnableScheduling` 已在主 Application 类启用
19. **JWT 密钥长度校验**（`TokenService.java`）：构造器在生成 `SecretKey` 前校验 `jwtSecret` 和 `internalSecret` 的 UTF-8 字节长度 ≥ 32（256 bits for HMAC-SHA256），不满足时抛出 `IllegalArgumentException` 使应用启动失败。避免运行时因弱密钥导致难以诊断的签名/验证错误
20. **API Key 加密密钥校验**（`ApiKeyEncryptionConfig.java`）：`aesBytesEncryptor` Bean 在 Base64 解码 `API_KEY_ENCRYPTION_SECRET` 时捕获 `IllegalArgumentException`，提供明确的错误信息指出密钥不是有效 Base64 格式，区别于解码后长度不等于 32 字节的错误
21. **MemoryService batchRetrieve 部分结果降级**（`MemoryService.java`）：当 5 路并发 DB 查询中任一路超时或异常时，不再抛出 `CompletionException` 导致整个 batch 失败——改为取消未完成的 Future、日志记录后返回已完成的部分结果（未完成路返回空列表/null）。`safeGet(future, default)` 辅助方法对 cancelled/failed/incomplete 的 Future 返回默认值
22. **Marketplace installCount 原子递减**（`MarketplaceItemRepository.java`）：`decrementInstallCount()` 改为 `UPDATE ... SET count = count - 1 WHERE id = :id AND count > 0`（返回 `int`），防止计数下溢到负数。调用方（`MarketplaceService.uninstall()`、`UserSkillService.delete()`）检查返回值为 0 时记录 WARN 日志，帮助诊断计数器不一致问题

---

## 如何保持本文件更新

发生以下变更时，必须同步更新本文件及对应 `docs/` 文档：

- 新增或修改 REST 端点 → 更新 `docs/API_REFERENCE.md`
- 新增 Flyway 迁移脚本 → 更新 `docs/ARCHITECTURE.md`
- 新增环境变量 → 更新本文件环境变量表
- 安全模型变更 → 更新 `docs/SECURITY.md`
- 编码规范变化 → 更新 `docs/CODING_STANDARDS.md`

---

## Git 提交规范

英文，祈使语气：

```
add conversation history endpoint GET /api/v1/conversations/{id}/messages
fix jwt refresh token expiry not persisted to database
add flyway migration V16 for new feature
```

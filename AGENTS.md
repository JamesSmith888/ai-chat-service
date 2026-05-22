# AGENTS.md

本文件是 AI 编码 Agent 处理 **ai-chat-service**（Java 业务服务）时的权威入口文档。
开始任何修改前请先阅读本文件及相关 `docs/` 文档。每当架构、技术栈或规范发生变化时，必须同步更新本文件。

---

## 项目概述

本服务是整个 AI 聊天系统的**业务与持久化核心层**，负责：

- 用户注册、登录、JWT 签发与刷新
- 会话（Conversation）和消息（Message）的 CRUD、持久化与全文检索（`conversations` / `conversation_messages` 档案层；与 `user_memories` 长期记忆层分离）
- 匿名用户消息额度的服务端持久化（按设备 UUID 跟踪，登录后可迁移）
- 用户自定义 Agent Skills 的存储与 CRUD（`user_skills` 表）
- 用户 API Key 配置的加密存储（`user_api_configs` 表，AES-256-GCM 加密）
- 用户长期记忆（`user_memories` 表，float8[] embedding，PL/pgSQL 余弦相似度）
- 订阅推送 / 站内信（`user_subscriptions` + `push_notification_contents`）
- 扩展市场（MCP & Skills 官方市场 + 第三方注册表）
- 全局运行时设置（`system_settings` 表，Flyway V34/V35/V36）— Admin UI 可调的 31 个 Agent 运行时旋钮，Python 定期拉取

---

## 文档索引

详细规范已拆分到 `docs/` 目录，按需查阅：

| 文档 | 内容 |
|------|------|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 技术栈、目录结构、Flyway 迁移版本表 |
| [docs/API_REFERENCE.md](docs/API_REFERENCE.md) | 所有 REST 端点（Auth / Quota / MCP / Skills / ApiConfig / Memory / WebSearch / Subscription / Marketplace） |
| [docs/SECURITY.md](docs/SECURITY.md) | JwtFilter 行为、SecurityConfig 授权规则、AES-256-GCM 加密、内部 JWT；JWT 时钟容差 / 密钥长度校验 / API Key 加密密钥校验 / MemoryService value 上限 |
| [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md) | 包结构、REST 规范、Controller 格式、DB 迁移、错误处理、日志、测试；数据库与原子操作（路径遍历 / SQL escape / 计数器原子 / Skills↔Marketplace 同步 / N+1 / FTS / batchRetrieve 线程池 / 性能索引 / 调度任务 / JVM 堆） |

---

## 快速启动

**本地开发**（仅供个人机；in-process 模式，单 JVM）：

```bash
./mvnw spring-boot:run           # 启动（需要本地 PostgreSQL 或 Docker）
./mvnw test                      # 所有测试
./mvnw test -Dgroups=unit        # 仅单元测试
./mvnw test -Dgroups=integration # 仅集成测试（需要 Docker）
./mvnw package -DskipTests       # 构建 JAR
```

**生产 / 公网测试环境**（必须 `java -jar` + 进程守护 + cgroup 内存限制三件套）：

```bash
./mvnw -DskipTests package
JAVA_TOOL_OPTIONS="-Xmx512m -Xms256m -XX:MaxMetaspaceSize=256m -XX:+ExitOnOutOfMemoryError -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/var/log/ai-chat-service/" \
  java -jar target/ai-chat-service-*.jar
# 配 systemd Restart=always + MemoryMax=900M（小于主机物理内存留 buffer）
```

**禁止**在公网测试或生产用 `mvn spring-boot:run`——一旦 `pom.xml` 出现 `<jvmArguments>`（出于任何"防 OOM"目的），plugin 会强制 fork 出子 JVM，Maven 父 JVM 仍以默认 ergonomic `-Xmx` 常驻，整体 RSS 翻倍后被 OOM-Killer SIGKILL（exit 137）。详见核心约束 #12 与 [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md#jvm-堆大小限制--部署模式)。

---

## 环境变量

| 变量名 | 必填 | 说明 |
|---|---|---|
| `DB_URL` | 是 | PostgreSQL URL，如 `jdbc:postgresql://localhost:5432/aichat` |
| `DB_USERNAME` | 是 | 数据库用户名 |
| `DB_PASSWORD` | 是 | 数据库密码 |
| `JWT_SECRET` | 是 | JWT 签名密钥（≥ 32 字节 UTF-8） |
| `JWT_ACCESS_EXPIRY_MINUTES` | 否 | 访问令牌有效期（分钟），默认 15 |
| `JWT_REFRESH_EXPIRY_DAYS` | 否 | 刷新令牌有效期（天），默认 180。滑动窗口模式：每次续签发新 token，活跃用户永不过期；仅修改密码时强制全设备重新登录 |
| `INTERNAL_JWT_SECRET` | 是 | 与 ai-chat-agent 内部通信的共享密钥（≥ 32 字节 UTF-8） |
| `API_KEY_ENCRYPTION_SECRET` | 是 | AES-256-GCM 加密密钥（Base64 32 字节） |
| `JAVA_TOOL_OPTIONS` | 否（生产/公网测试**强制**） | 仅 `java -jar` 启动时生效。推荐 `-Xmx512m -Xms256m -XX:MaxMetaspaceSize=256m -XX:+ExitOnOutOfMemoryError -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/var/log/ai-chat-service/`。`mvn spring-boot:run` 不读此变量；本地开发不需要。详见核心约束 #12 |

所有环境变量通过 `.env` 文件加载，`.env` 不提交版本控制，提交 `.env.example`。

---

## 核心约束（必须遵守）

> 这 19 条是不可妥协的工程红线与跨服务契约。所有详细技术规范见 `docs/` 文档。

1. **Schema 变更必须走 Flyway**：JPA 只做 `validate`（已从 `update` 迁移完成）。Flyway 已启用（`flyway.enabled=true`），`baseline-on-migrate=true` + `baseline-version=21`：存量非空 DB 在首次启动时自动基线化并仅执行 V22+；新空 DB 顺序执行 V1→最新版。
2. **默认 POST**：PUT/DELETE/PATCH/`@RequestParam` 均不使用；所有请求参数封装为 Request 对象，所有响应封装为 `ApiResponse<T>`。
3. **Controller 方法体禁止业务逻辑**，全部下沉到 Service。
4. **鉴权在过滤器层统一完成**，Service 层不做鉴权判断。
5. **内部端点鉴权**：所有 `*InternalController` 使用 `validateAndExtractUserId(String authHeader)` 从内部 JWT 的 `uid` Claim 中提取 `Long` 型 userId，并返回 401 若 Claim 缺失或签名无效。**禁止**读取 `@RequestHeader("X-User-Id")` 作为身份标识——该 Header 可被服务内部任意伪造（OWASP A01）。详见 [docs/SECURITY.md](docs/SECURITY.md#内部-jwt-与跨服务认证)。
6. **Java → Python 内部调用**：所有主动调用 Python 的场景必须使用 `tokenService.generateInternalTokenForUser(String.valueOf(userId))` 生成带 `uid` Claim 的用户级 JWT，**禁止**使用 `generateInternalServiceToken()`（不含 `uid` Claim，Python 侧会返回 401）。
7. **路径遍历防护**：所有接受文件名参数的内部端点必须调用 `validateFilename()` 拒绝包含 `..`、`/`、`\`、`\0` 字符的输入。详见 [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md#路径遍历防护)。
8. **SQL LIKE 安全**：所有向 `ILIKE`/`LIKE` 传递用户输入的查询必须先通过 `escapeLikeKeyword()` 转义 `\`、`%`、`_`，并加 `ESCAPE '\\'`，防止通配符注入导致全表扫描。详见 [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md#sql-关键词搜索安全)。
9. **并发写操作使用原子查询**：计数器递增、评分写操作必须使用 `@Modifying` 原生 `UPDATE ... SET count = count + 1` 或 `INSERT ... ON CONFLICT DO UPDATE`；禁止 read-modify-write 模式。详见 [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md#并发写操作使用原子查询)。
10. **`MemoryService.batchRetrieve` 必须使用专用线程池** `memoryQueryExecutor`（8 线程固定池），**禁止** `ForkJoinPool.commonPool()`——后者在 JDBC 阻塞时无界扩展线程池，导致 OOM-Killer。详见 [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md#专用线程池oom-防护)。
11. **Marketplace install / uninstall 必须对所有 `itemType` 对称**：`install()` 给 SKILL / MCP 都创建用户域记录（`user_skills` / `mcp_server_configs`）；`uninstall()` **必须**调用对应域服务的 `deleteByNameIfExists(user, name)` 反向清理。MCP 历史漏掉这一步，导致用户卸载后 `mcp_server_configs` 留下孤儿行、再次 install 时撞 `(user_id, name)` 唯一约束抛 "MCP server name already exists"。任何新增 `itemType`（如 `AGENT`/`PROMPT`）必须同时在两个分支挂上对应的 `deleteByNameIfExists`；该方法必须用 `findByUserIdAndName` + 存在则 `delete` 的幂等模式（与并发 uninstall 安全），并在 `*Repository` 暴露 `findByUserIdAndName(Long, String)`。
12. **`pom.xml` 的 `spring-boot-maven-plugin` 禁止设置 `<jvmArguments>`**：该参数会让 plugin 强制走 fork 模式（spawn 子 JVM 才能注入 JVM flags），结果 Maven **父 JVM 仍以默认 ergonomic `-Xmx`（≈ 物理内存 1/4）**常驻、Boot **子 JVM** 又叠加配置的 `-Xmx`，整体 RSS 翻倍。在小型公网测试机上数小时即被 cgroup / Linux OOM-Killer SIGKILL（exit 137，无 hprof）。**生产事故**：2026-04-29 commit `7149ca3` 在 `pom.xml` 加入 `<jvmArguments>-Xmx512m -Xms256m</jvmArguments>` 后部署到公网测试环境，9 h 13 min 后被 OOM-Killer 杀掉。**红线**：① `pom.xml` 永远不放 `<jvmArguments>`；② `mvn spring-boot:run` 仅供个人本地开发；③ 公网测试 / 生产环境**必须** `java -jar` + `JAVA_TOOL_OPTIONS` + 进程守护 + cgroup `MemoryMax`（systemd `MemoryMax=900M` 或 docker `--memory=900m`，**必须**小于主机物理内存留 buffer，让 OOM-Killer 命中本进程而非殃及 PostgreSQL/sshd）；④ JVM flag 必须含 `-XX:MaxMetaspaceSize=256m`（防 metaspace 缓慢膨胀）+ `-XX:+ExitOnOutOfMemoryError`（JVM 内 OOM 立刻退出让守护拉起）+ `-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=...`（留 hprof 可分析）。详见 [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md#jvm-堆大小限制--部署模式)。

13. **Refresh-token rotation 必须用单语句原子 UPDATE 消费**（[`AuthService.refresh()`](src/main/java/org/jim/aichatservice/auth/AuthService.java) + [`RefreshTokenRepository.consumeIfActive`](src/main/java/org/jim/aichatservice/auth/RefreshTokenRepository.java)）：历史实现是 `findByToken` → 内存校验 `revoked` → `setRevoked(true)` → `save`，构成典型的 RFC 6819 §5.2.2.3 "Refresh Token Replay" race window。两个并发 refresh 请求带同一 token 都能通过 `revoked == false` 检查并产出两套新 access/refresh，让被泄露的 token 无限续命。修复必须使用 `@Modifying @Query("UPDATE RefreshToken r SET r.revoked = true WHERE r.token = :token AND r.revoked = false")` 单语句原子 UPDATE 返回行数；只有得到 `1` 的那个事务有权签发新 token，其余得到 `0` 的请求一律 401。**禁止**用 `PESSIMISTIC_WRITE` 行锁替代——单语句 UPDATE 在所有事务隔离级别下都安全，性能也更好。新增任何"消费一次性凭据"的端点（一次性密码、reset-password token、邮箱验证 token）必须复用同模式的原子 UPDATE。

14. **`/auth/register` 必须把 `DataIntegrityViolationException` 映射成 4xx，禁止泄漏 5xx**（[`AuthService.register()`](src/main/java/org/jim/aichatservice/auth/AuthService.java) + [`GlobalExceptionHandler.handleDataIntegrity`](src/main/java/org/jim/aichatservice/common/GlobalExceptionHandler.java)）：唯一约束（email / username）在 TOCTOU 窗口里被并发 INSERT 撞中后会抛 `DataIntegrityViolationException`，未处理则透传成 500。修复：① `register()` try/catch 该异常并按 root-cause message 含 `email` / `username` 映射成对应 `BadRequestException`，包含模糊兜底 "Username or email already taken"；② `GlobalExceptionHandler` 增加 `@ExceptionHandler(DataIntegrityViolationException.class) → HTTP 409` 作为最后一道防线，body 经 sanitisation 不泄漏 SQL/列名。**红线**：任何写表受 `UNIQUE` / `CHECK` 约束保护的端点（注册 / 创建 skill / 创建 MCP server / API 配置创建）都必须遵循同模式——业务层 try/catch 映射友好 4xx，GlobalExceptionHandler 兜底 409。

15. **会话档案层必须独立于长期记忆层，默认服务端同步登录用户消息**（[`conversation/`](src/main/java/org/jim/aichatservice/conversation) + Flyway V31/V32）：`conversations` / `conversation_messages` 是跨设备、跨会话检索用 transcript archive；`user_memories` 只保存 profile / note / episodic / procedural / summary 等高价值长期记忆。**禁止**把完整对话流水、完整工具结果或生成图历史塞进 `user_memories`。Flutter 登录用户默认同步完整普通消息正文、生成图片 `prompt/image_url/model/aspect_ratio/cached`、`citations`、`usageMetadata`、`planMetadata`、工具调用/结果摘要，以及 supplement 5 字段（`isSupplement` / `supplementId` / `supplementMode` / `supplementAcknowledged` / `supplementAutoSent`）；匿名用户仍本地保存。`conversation_messages.metadata` 只允许保存 supplement 5 字段，引用、用量、计划等结构化数据必须进 V32 顶层 JSONB 列，禁止重新塞回 metadata。搜索端点必须按 `user_id` 隔离，优先 FTS，再 ILIKE fallback，再 recent fallback；搜索 hit 只能透出紧凑正文片段、生成图 metadata、citations / usage / plan 摘要与 allow-list message metadata，禁止返回完整 JSONB metadata。`by-thread-id` 带消息时必须使用 `conversation.archive.message-window-limit` 或请求 `messageLimit` 的有限窗口，禁止无界返回完整 transcript。工具结果只能存摘要和 allow-list metadata，禁止保存大 payload、凭据、文件全文。内部端点 `/api/v1/conversations/internal/**` 必须从 internal JWT `uid` claim 提取用户身份，禁止 `X-User-Id`。

16. **Developer Agent 工件归档必须保持紧凑、可检索、按用户隔离**（跨服务设计入口：[../ai-chat-agent/docs/DEVELOPER_AGENT_CAPABILITIES.md](../ai-chat-agent/docs/DEVELOPER_AGENT_CAPABILITIES.md)）：后续支持代码搜索、patch lifecycle、terminal session、typed subagent、测试报告或 PR/report artifact 时，Java 只能保存 compact artifact metadata（类型、状态、文件列表摘要、增删行数、命令行/cwd、exit_code、duration、命中数量、ref_id 等）和 allow-list message metadata；禁止保存完整 patch、大 stdout/stderr、文件全文、完整工具 JSON、凭据或 workspace 外路径明文。新增字段必须走 Flyway + DTO/schema/search/session_search 四端同步，搜索响应继续受 `messageLimit` 限窗和 `user_id` 隔离。

17. **Marketplace 内部安装端点必须复用公开安装语义并从 internal JWT `uid` 鉴权**（[`MarketplaceInternalController`](src/main/java/org/jim/aichatservice/marketplace/MarketplaceInternalController.java) + [`MarketplaceService.installInternal`](src/main/java/org/jim/aichatservice/marketplace/MarketplaceService.java)）：Python Agent 安装官方 SKILL/MCP 时调用 `POST /api/v1/marketplace/internal/install`，Controller 必须校验内部 JWT 并从 `uid` claim 提取用户，禁止读取 `X-User-Id`。实现必须委托 `MarketplaceService.install` 同一语义链路，保持 install record、下载计数、重复名称错误、SKILL/MCP 域写入与 Flutter Marketplace UI 一致；禁止 Python 或内部端点绕过 marketplace 记录直接写 `user_skills` / `mcp_server_configs`。

18. **Skills 内部列表必须透传 `allowedTools`，保持 Python 运行时 Skill 工具契约完整**（[`UserSkillInternalListResponse`](src/main/java/org/jim/aichatservice/skills/dto/UserSkillInternalListResponse.java) + [`UserSkillService.listEnabledByUserId`](src/main/java/org/jim/aichatservice/skills/UserSkillService.java)）：`POST /api/v1/skills/internal/list` 返回给 Python 的每个 skill item 必须包含 `allowedTools` 字段，语义与公开 Skill DTO / SKILL.md frontmatter 保持一致。Python `activate_skill` 会把它解析为 active skill contract 并在 `prepare_tools` 中收窄工具池；漏传该字段会让 Skill 退化为纯文本建议，导致 Agent 可能忽略 skill 指定的 HTTP/API 工作流而误用本地源码搜索。新增或重命名 Skill metadata 字段时，必须同步公开 DTO、内部 DTO、Python `UserSkillEntry` 与文档。

19. **Skills 内部列表必须透传 runtime metadata 与 compatibility，保持 Python 脱敏执行契约完整**（[`UserSkillInternalListResponse`](src/main/java/org/jim/aichatservice/skills/dto/UserSkillInternalListResponse.java) + [`UserSkillService.listEnabledByUserId`](src/main/java/org/jim/aichatservice/skills/UserSkillService.java)）：`POST /api/v1/skills/internal/list` 每项必须继续返回 `compatibility` 与 `metadata`，其中 `metadata` 可包含 `requiredEnv` / `optionalEnv` / `allowedHosts` / `baseUrlEnv` / `httpAuth`。Python 侧会把这些字段归一化为 active Skill runtime contract，用于 `desktop__check_environment` 与 `desktop__http_request(url_from_env/auth_from_env)`；漏传会导致 Agent 看不到 env/host/auth 约束，退化为询问用户密码或猜测本地源码。新增或重命名这些字段必须同步公开 DTO、内部 DTO、Python parser/client、Flutter executor 文档与测试。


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

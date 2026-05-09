# API 参考

所有端点均使用版本前缀 `/api/v1/...`，默认 POST 请求，响应包裹在 `ApiResponse<T>` 中。

## Auth API（认证）

| 端点 | 鉴权 | 说明 |
|---|---|---|
| `POST /api/v1/auth/register` | 无 | 注册并签发 JWT |
| `POST /api/v1/auth/login` | 无 | 登录并签发 JWT |
| `POST /api/v1/auth/refresh` | 无 | 用 refresh token 换取新 access token |
| `POST /api/v1/auth/validate` | JWT（Header） | Python 内部校验 JWT，返回 `{userId, username, role}` |
| `POST /api/v1/auth/change-password` | JWT | 修改密码（校验 `currentPassword`，**吊销该用户所有 refresh token**）|
| `POST /api/v1/auth/delete-account` | JWT | 永久删除账号（需 `password` 确认），级联删除所有关联数据 |

- `change-password` 请求体：`{currentPassword, newPassword}`（newPassword ≥ 8 字符）
- `delete-account` 级联删除：`refresh_tokens`、`mcp_server_configs`、`user_skills`、`user_api_configs`

## Quota API（匿名额度）

| 端点 | 鉴权 | 说明 |
|---|---|---|
| `POST /api/v1/quota/anonymous/get` | 无 | 按 `deviceId` 获取计数（不存在则创建，初始值 0）|
| `POST /api/v1/quota/anonymous/increment` | 无 | 按 `deviceId` 计数 +1 |
| `POST /api/v1/quota/anonymous/transfer` | 无 | 将设备计数迁移至认证会话（设备计数重置为 0）|

- `deviceId` 为 Flutter 端生成的 UUID v4，存储在 `flutter_secure_storage`
- 次数限制的**执行**由 Flutter 前端负责，Java 侧只做存储

## MCP API（用户 MCP 服务器配置）

| 端点 | 鉴权 | 说明 |
|---|---|---|
| `POST /api/v1/mcp/servers/create` | JWT | 创建配置（`requiresAuth` 可选，默认 false）|
| `POST /api/v1/mcp/servers/list` | JWT | 查询当前用户所有配置 |
| `POST /api/v1/mcp/servers/delete` | JWT | 删除指定配置（by id）|
| `POST /api/v1/mcp/servers/toggle` | JWT | 启用/禁用某条配置 |
| `POST /api/v1/mcp/servers/import` | JWT | 批量导入标准 JSON 格式（仅 HTTP 类型）|
| `POST /api/v1/mcp/servers/inspect` | JWT | 连接 MCP server 并返回 tools/resources/prompts（转发 Python inspect 接口）|
| `POST /api/v1/mcp/internal/servers/list` | 内部 JWT | Python 专用：按 user_id 返回已启用配置列表 |

- `(user_id, name)` 唯一约束，重名时 create 抛 400
- `requiresAuth=true` 时 Python 将该服务器 tool prefix 加入授权必需集合

## Skills API（用户 Agent Skills）

| 端点 | 鉴权 | 说明 |
|---|---|---|
| `POST /api/v1/skills/create` | JWT | 创建 skill（name 正则 `^[a-z][a-z0-9-]*$`，最长 64 字符）|
| `POST /api/v1/skills/list` | JWT | 查询所有 skills |
| `POST /api/v1/skills/update` | JWT | 更新 description/body（name 不可修改）|
| `POST /api/v1/skills/delete` | JWT | 删除（by id）|
| `POST /api/v1/skills/toggle` | JWT | 启用/禁用 |
| `POST /api/v1/skills/internal/list` | 内部 JWT | Python 专用：从 internal JWT `uid` claim 提取用户并返回已启用的 skills；每项必须包含 `name` / `description` / `body` / `compatibility` / `metadata` / `allowedTools` / `files`，其中 `allowedTools` 是 Python `activate_skill` 后的运行时工具边界契约，`metadata` 可携带 `requiredEnv` / `optionalEnv` / `allowedHosts` / `baseUrlEnv` / `httpAuth` 等 runtime requirements |

## ApiConfig API（用户 API Key 配置）

| 端点 | 鉴权 | 说明 |
|---|---|---|
| `POST /api/v1/apiconfig/create` | JWT | 新建配置（不自动激活；同供应商可多条；异步触发 Python 缓存失效）|
| `POST /api/v1/apiconfig/update` | JWT | 按 id 更新（null 字段保留原值）|
| `POST /api/v1/apiconfig/list` | JWT | 查询所有配置（脱敏 key）|
| `POST /api/v1/apiconfig/activate` | JWT | 激活指定配置，其余自动取消激活 |
| `POST /api/v1/apiconfig/delete` | JWT | 删除（by id）|
| `POST /api/v1/apiconfig/active` | JWT | 返回激活配置（脱敏）|
| `POST /api/v1/apiconfig/internal/active` | 内部 JWT | Python 专用：返回激活配置的**明文 API Key** |
| `POST /api/v1/apiconfig/internal/by-id` | 内部 JWT | Python 专用：按 configId 返回指定配置明文（校验所有权）|
| `POST /api/v1/apiconfig/internal/all` | 内部 JWT | Python 专用：返回用户所有配置明文（active 排最前，按 createdAt 排序），用于跨 Provider 图片生成发现 |
| `POST /api/v1/apiconfig/internal/flag-needs-update` | 内部 JWT | Python 专用：将激活配置 `needs_update` 设为 true |

- 支持供应商：`deepseek`、`openai`、`anthropic`、`google`、`custom`
- `supportsVision` 可选 Boolean（默认 true）；`needsUpdate=true` 时 Flutter 显示告警 banner
- `contextWindow` 可选 Integer（input tokens 上限，1–2,000,000）；`update` 端点支持发送 `0` 作为**显式清除哨兵**，Service 层翻成 `NULL` 让 Python agent 重新走自动解析（provider 响应 → 静态启发表）；Create 端点拒绝 `0`。三态语义：`null=保留` / `0=清除` / `>0=用户 override`
- API Key 用 AES-256-GCM 加密存储（见 `docs/SECURITY.md`）

## Memory API（用户长期记忆）

| 端点 | 鉴权 | 说明 |
|---|---|---|
| `POST /api/v1/memory/list` | JWT | 列出当前用户所有记忆（可选 `memoryType` 过滤）|
| `POST /api/v1/memory/delete` | JWT | 按 UUID 删除单条 |
| `POST /api/v1/memory/clear` | JWT | 清除当前用户所有记忆 |
| `POST /api/v1/memory/internal/put` | 内部 JWT | Python 写入/更新记忆（含向量 embedding）|
| `POST /api/v1/memory/internal/get` | 内部 JWT | Python 精确查询单条 |
| `POST /api/v1/memory/internal/search` | 内部 JWT | Python 三层检索（向量→关键字→最近）|
| `POST /api/v1/memory/internal/list` | 内部 JWT | Python 列出某类型记忆 |
| `POST /api/v1/memory/internal/delete` | 内部 JWT | Python 删除指定键记忆 |
| `POST /api/v1/memory/internal/batch-retrieve` | 内部 JWT | Python 一次请求获取全部 5 类记忆（profile/notes/episodic/procedural/summary），单 readOnly 事务 |

- 5 种记忆类型：`profile`（单例 merge）、`note`（集合 insert）、`episodic`（时间线）、`procedural`（行为规则）、`summary`（thread 摘要）
- 容量限制：notes ≤ 500、episodic ≤ 200、procedural ≤ 50；超限驱逐最旧条目
- Embedding 存储为 `float8[]`（不依赖 pgvector），相似度通过 PL/pgSQL `cosine_similarity()` 计算
- Schema：V8；唯一约束 `(user_id, memory_type, namespace, mem_key)`

## Conversation Archive API（会话档案）

| 端点 | 鉴权 | 说明 |
|---|---|---|
| `POST /api/v1/conversations/sync` | JWT | Flutter 登录用户同步本地会话消息；幂等 upsert by `(user, threadId, clientMessageId)` |
| `POST /api/v1/conversations/search` | JWT | 搜索当前用户的会话档案，优先 FTS，失败/无结果时回退 ILIKE 与最近消息 |
| `POST /api/v1/conversations/list` | JWT | 列出最近会话元数据 |
| `POST /api/v1/conversations/by-thread-id` | JWT | 按 `threadId` 读取会话，可选带消息 |
| `POST /api/v1/conversations/delete` | JWT | 按 `threadId` 软删除会话 |
| `POST /api/v1/conversations/internal/search` | 内部 JWT | Python `session_search` 专用；从 internal JWT `uid` claim 提取用户 |
| `POST /api/v1/conversations/internal/by-thread-id` | 内部 JWT | Python 按 `threadId` 拉取有限上下文 |

- 档案层表：`conversations` / `conversation_messages`（Flyway V31），与 `user_memories` 长期记忆层分离。
- `sync` payload 包含普通消息正文、生成图片 `prompt/image_url/model/aspect_ratio/cached`、工具调用/结果摘要、顶层 `citations` / `usageMetadata` / `planMetadata`，以及 allow-list `metadata`（当前 supplement 5 字段：`isSupplement` / `supplementId` / `supplementMode` / `supplementAcknowledged` / `supplementAutoSent`）；禁止上传完整工具 payload、文件全文、凭据。引用、用量、计划字段禁止塞回 `metadata`。
- `source` 是通用来源标签，默认 `chat`；不要把具体客户端名称写入服务端默认值。
- 搜索结果只返回紧凑 hit：标题、threadId、role、时间、snippet、生成图 metadata、citations / usage / plan 摘要与 allow-list message metadata；完整 transcript 需按 `threadId` 另取有限窗口。`by-thread-id` 请求可传 `messageLimit`（1–500），未传时由 `conversation.archive.message-window-limit` 默认限制。当前 search metadata allow-list 仅包含 supplement 5 字段，禁止透传完整 JSONB metadata。

## WebSearch API（用户网络搜索 API Key 配置）

| 端点 | 鉴权 | 说明 |
|---|---|---|
| `POST /api/v1/websearch/save` | JWT | 保存 API Key（upsert by provider）；自动激活并通知 Python 缓存失效 |
| `POST /api/v1/websearch/list` | JWT | 查询所有搜索配置（key 脱敏）|
| `POST /api/v1/websearch/activate` | JWT | 激活指定配置 |
| `POST /api/v1/websearch/deactivate` | JWT | 取消所有激活（恢复使用 DuckDuckGo）|
| `POST /api/v1/websearch/delete` | JWT | 删除（by id）|
| `POST /api/v1/websearch/active` | JWT | 返回激活配置（key 脱敏），无激活则返回 null |
| `POST /api/v1/websearch/internal/active` | 内部 JWT | Python 专用：返回激活配置的**明文 API Key** |

- 支持供应商：`tavily`、`brave`、`serper`；DuckDuckGo 为免费默认值，不存数据库
- `(user_id, provider)` 唯一约束；Schema：V12

## Subscription & Notification API（订阅推送 / 站内信）

| 端点 | 鉴权 | 说明 |
|---|---|---|
| `POST /api/v1/subscriptions/create` | JWT | 创建定时推送订阅 |
| `POST /api/v1/subscriptions/list` | JWT | 查询所有订阅 |
| `POST /api/v1/subscriptions/update` | JWT | 更新订阅（按 id）|
| `POST /api/v1/subscriptions/delete` | JWT | 删除（按 id）|
| `POST /api/v1/subscriptions/toggle` | JWT | 启用/禁用 |
| `POST /api/v1/subscriptions/internal/create` | 内部 JWT | Python Agent 工具：从 internal JWT `uid` claim 提取用户并创建订阅 |
| `POST /api/v1/notification/inbox/list` | JWT | 分页列出站内信（默认每页 20 条）|
| `POST /api/v1/notification/inbox/detail` | JWT | 获取单条详情（自动标记已读）|
| `POST /api/v1/notification/inbox/read` | JWT | 标记单条已读 |
| `POST /api/v1/notification/inbox/read-all` | JWT | 标记所有已读 |

- `SubscriptionScheduler`：`@Scheduled(fixedDelay=60_000)` 查询 `next_execute_at <= now LIMIT 50`；`@Async` 调用 Python `POST /api/v1/subscriptions/execute`（90s 超时专用 Bean `subscriptionAgentRestClient`）
- Schema：V15（`user_subscriptions` + `push_notification_contents`）

## Marketplace API（扩展市场）

| 端点 | 鉴权 | 说明 |
|---|---|---|
| `POST /api/v1/marketplace/list` | 无 | 分页列出（支持 itemType/categoryId/keyword/sortBy 过滤）|
| `POST /api/v1/marketplace/featured` | 无 | 精选推荐（最多 10 条）|
| `POST /api/v1/marketplace/categories` | 无 | 返回所有分类 |
| `POST /api/v1/marketplace/detail` | 无（登录时附带用户状态）| 扩展详情 |
| `POST /api/v1/marketplace/registries` | 无 | 第三方市场注册表 |
| `POST /api/v1/marketplace/install` | JWT | 一键安装（委托给 McpServerConfigService 或 UserSkillService）|
| `POST /api/v1/marketplace/internal/install` | Internal JWT (`uid`) | Python Agent 代表用户安装官方 Marketplace item；复用 `MarketplaceService.install` 语义 |
| `POST /api/v1/marketplace/uninstall` | JWT | 取消安装记录（不删除已配置的 MCP/Skill）|
| `POST /api/v1/marketplace/rate` | JWT | 提交/更新评分（1–5），原子更新统计 |
| `POST /api/v1/marketplace/admin/**` | ADMIN JWT | 管理端 CRUD（items/categories/registries）|

- 5 张表：`marketplace_categories`、`marketplace_items`、`marketplace_ratings`、`marketplace_installs`、`marketplace_registries`（V9 迁移）
- `itemType`：`'MCP'` 或 `'SKILL'`（VARCHAR，非 ENUM）
- `internal/install` 仅供 ai-chat-agent 使用；Controller 必须从内部 JWT 的 `uid` claim 提取用户，禁止读取 `X-User-Id`
- Seed 数据（V9）：9 个内置分类 + 3 个第三方注册表（Smithery、Glama、mcp.run）

## Model Catalog API（模型上下文窗口字典）

| 端点 | 鉴权 | 说明 |
|---|---|---|
| `POST /api/v1/model-catalog/list` | JWT | 列出全部 catalog 行（运维 / 管理 UI 使用） |
| `POST /api/v1/model-catalog/admin/unknowns` | JWT（计划升级 ADMIN） | 最近 30 天 Python 端上报的 `(provider, model)` 未命中观测，驱动 ops 闭环新增 catalog 行 |
| `POST /api/v1/model-catalog/internal/resolve` | 内部 JWT | Python `app/clients/model_catalog_client.py` 调用：按 `(provider, model)` 顺序匹配 `pattern_type` ∈ {`exact`, `prefix`, `regex`}，返回 `{context_window, source, matched_pattern, matched_pattern_type}` 或 `data: null`（明确未命中）|
| `POST /api/v1/model-catalog/internal/list-all` | 内部 JWT | 批量同步路径（预留） |
| `POST /api/v1/model-catalog/internal/report-unknown` | 内部 JWT | Python 端 `unknown` 状态 fire-and-forget 上报，落 `model_catalog_unknown` 表累计观测计数 |
| `POST /api/v1/model-catalog/cache/invalidate` | 内部 JWT | Python ← Java 推送：`ModelCatalogService` 任意写操作后 `invalidatePythonCacheAsync()` 异步触发，Python 立即清进程内 TTL 缓存 |

- V30 表 `model_catalog(provider, model_pattern, pattern_type, context_window, source, matched_pattern)`：`source ∈ {official_doc, community_inferred, user_reported}` CHECK，operator 维护
- 服务端使用 Caffeine `5 min` 缓存；Python 端 TTL（`MODEL_CATALOG_REFRESH_TTL_SECONDS` 默 900s）+ stale-while-revalidate + 单飞去重；任一侧失败 fail-open，Python 退化到内联 `_TABLE` heuristics
- 内部端点签名校验通过 `tokenService` 内部 JWT；catalog 是全局非 per-user 资源，Python 调用方使用 `build_internal_token("system")` 哨兵 uid，Python 侧 `validate_internal_token` 仅校签名
- 详见 ai-chat-agent `docs/CODING_STANDARDS.md` 约束 #57（四层 fallback 解析 + provenance）

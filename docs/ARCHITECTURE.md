# 架构总览

## 系统位置

```
Flutter（移动端）
    |-- HTTP/REST --> [本服务] ai-chat-service（端口 8080）
                         ^
                         |-- 内部 REST <-- ai-chat-agent（Python，端口 8001）
```

## 技术栈

| 类别 | 详情 |
|---|---|
| 语言 | Java 25 |
| 框架 | Spring Boot 4.0.3 |
| 构建工具 | Maven 3.9.x（Maven Wrapper） |
| Web 层 | Spring Web MVC |
| 持久化 | Spring Data JPA / Hibernate |
| 数据库迁移 | Flyway |
| 数据库 | PostgreSQL |
| 认证 | Spring Security + JWT |
| 代码简化 | Lombok |
| 单元测试 | JUnit 5 + Mockito |
| 集成测试 | Testcontainers（PostgreSQL） |

## 目录结构

```
ai-chat-service/
├── AGENTS.md
├── docs/                                # 详细规范文档（见各文件）
├── pom.xml
├── mvnw / mvnw.cmd
├── src/
│   ├── main/
│   │   ├── java/org/jim/aichatservice/
│   │   │   ├── AiChatServiceApplication.java
│   │   │   ├── user/                   # 用户域（User / UserRepository / UserService / UserController）
│   │   │   ├── conversation/           # 会话档案域（Conversation / ConversationMessage / ConversationService / public+internal controllers）
│   │   │   ├── auth/                   # 认证域（AuthController / AuthService / TokenService / JwtFilter / RefreshToken）
│   │   │   │   └── dto/               # AuthResponse / LoginRequest / RegisterRequest / ValidateRequest / ValidateResponse / DeleteAccountRequest
│   │   │   ├── quota/                  # 匿名额度域（AnonymousQuota / QuotaService / QuotaController）
│   │   │   │   └── dto/
│   │   │   ├── mcp/                    # MCP 服务器配置域
│   │   │   │   ├── McpServerConfigController.java     # 用户端 CRUD + 批量导入
│   │   │   │   ├── McpServerInternalController.java   # Python 内部接口
│   │   │   │   └── dto/
│   │   │   ├── skills/                 # 用户 Agent Skills 域
│   │   │   │   ├── UserSkillController.java           # 用户端 CRUD
│   │   │   │   ├── UserSkillInternalController.java   # Python 内部接口
│   │   │   │   └── dto/
│   │   │   ├── apiconfig/              # 用户 API Key 配置域（含 AES-256-GCM 加密）
│   │   │   │   ├── crypto/            # ApiKeyEncryptionConfig + ApiKeyEncryptor
│   │   │   │   ├── UserApiConfigController.java       # 用户端 CRUD
│   │   │   │   ├── UserApiConfigInternalController.java # Python 内部接口
│   │   │   │   └── dto/
│   │   │   ├── memory/                 # 用户长期记忆域（embedding 存为 float8[]，PL/pgSQL 余弦相似度）
│   │   │   │   ├── MemoryController.java              # 用户端 list/delete/clear
│   │   │   │   ├── MemoryInternalController.java      # Python 内部接口
│   │   │   │   └── dto/
│   │   │   ├── websearch/              # 用户网络搜索 API Key 配置域（upsert-by-provider）
│   │   │   │   ├── UserSearchConfigController.java    # 用户端
│   │   │   │   ├── UserSearchConfigInternalController.java # Python 内部
│   │   │   │   └── dto/
│   │   │   ├── subscriptions/          # 订阅推送域（SubscriptionScheduler @Scheduled）
│   │   │   │   └── dto/
│   │   │   ├── notification/           # 站内信域（inbox list/detail/read）
│   │   │   │   └── dto/
│   │   │   ├── marketplace/            # 扩展市场域（items/categories/ratings/installs/registries）
│   │   │   │   └── dto/
│   │   │   ├── modelcatalog/           # 模型上下文窗口字典域（V30；operator 维护，Python 端经 ModelCatalogClient 拉取）
│   │   │   │   ├── ModelCatalogController.java        # 用户/admin 端 list/recent-unknowns
│   │   │   │   ├── ModelCatalogInternalController.java # Python 内部 resolve/list-all/report-unknown
│   │   │   │   ├── ModelCatalogService.java           # Caffeine 缓存 + invalidatePythonCacheAsync()
│   │   │   │   ├── ModelCatalogResolver.java          # exact/prefix/regex 匹配
│   │   │   │   └── dto/
│   │   │   └── config/                 # 配置（SecurityConfig / JacksonConfig / JpaConfig / AgentClientConfig）
│   │   └── resources/
│   │       ├── application.yml
│   │       └── db/migration/           # Flyway 迁移脚本（V1–V36）
│   └── test/
└── .env.example
```

## Flyway 迁移版本

| 版本 | 内容 |
|---|---|
| V1 | `create_users` |
| V2 | `create_anonymous_quota` |
| V3 | `create_mcp_server_configs` |
| V4 | `create_user_skills` |
| V5 | `create_user_api_configs` |
| V6 | `add_supports_vision_column` |
| V7 | `add_mcp_requires_auth` |
| V8 | `create_user_memories`（`float8[]` embedding，PL/pgSQL cosine_similarity）|
| V9 | `create_marketplace_tables`（5 张表 + 9 分类 + 3 注册表 seed）|
| V10 | `multi_apikey_per_provider`（删除 provider 唯一约束，`display_name` → `label`）|
| V11 | `add_amap_navigation_market_items`（高德导航 Skill seed）|
| V12 | `create_user_search_configs`（`UNIQUE(user_id, provider)`，AES-256-GCM）|
| V13 | `add_client_tools_skills`（更新 amap-navigation；新增 phone-call/sms/web-browser/app-launcher）|
| V14 | `add_is_builtin_to_marketplace_items`（标记 5 个内置 client-tool skills）|
| V15 | `create_subscriptions`（`user_subscriptions` + `push_notification_contents`）|
| V16 | `skills_multifile_frontmatter`（`user_skill_files` 表；SKILL.md 多文件支持）|
| V17 | `mcp_server_headers`（MCP server 自定义 HTTP headers 支持）|
| V18 | `add_enable_thinking_to_user_api_configs`（`enable_thinking BOOLEAN NOT NULL DEFAULT FALSE`）|
| V19 | `add_word_count_control_skill`（新增内置 skill：字数精准控制，`is_builtin=TRUE`）|
| V20 | `add_full_draft_verify_skill`（新增内置 skill：全文写完再验收，`is_builtin=FALSE`）|
| V21 | `add_marketplace_installs_item_index`（`marketplace_installs(item_id)` 索引，加速卸载/评分操作）|
| V22 | `drop_redundant_provider_unique_constraint`（删除 Hibernate 创建的 `uk3hwa0b418dtsc698mi88vo5tr` 遗留约束，彻底支持同厂商多配置）|
| V23 | `add_memory_fts`（`user_memories` 全文检索：`search_vector tsvector` + GIN 索引 + 触发器）|
| V24 | `add_skill_metrics`（`user_skills` 激活指标：`activation_count` + `last_activated_at`）|
| V25 | `add_performance_indexes`（3 个性能索引：memories user_type、marketplace featured、anonymous_quotas created_at）|
| V26 | `repair_memory_fts`（修复 FTS 触发器/索引）|
| V27 | `add_vision_model`（`user_api_configs` 新增 `vision_model VARCHAR(100)` 列，用户可配置专用视觉模型）|
| V28 | `add_context_window`（`user_api_configs.context_window INTEGER`，per-row 上下文窗口手动 override；`0` Service 层翻 NULL）|
| V29 | `create_user_preferences`（用户偏好键值表）|
| V30 | `create_model_catalog`（**全局** 模型上下文窗口字典表，`(provider, model_pattern, pattern_type, context_window, source)`，操作员维护；`source ∈ {official_doc, community_inferred, user_reported}` CHECK；服务端 Caffeine 5 min 缓存 + Python 端 TTL+SWR + invalidation broadcast。详见 ai-chat-agent 约束 #57） |
| V31 | `create_conversation_archive`（`conversations` / `conversation_messages` 跨会话 transcript 档案层，FTS + JSONB metadata；与 `user_memories` 长期记忆层分离，供 Python `session_search` 查询旧会话和生成图 prompt/URL） |
| V32 | `conversation_archive_structured_fields`（把 `citations` / `usage_metadata` / `plan_metadata` 从通用 `metadata` 拆为顶层 JSONB 字段，metadata 收紧为 supplement allow-list，并更新 FTS 索引） |
| V33 | `add_refresh_token_cleanup_index`（refresh token 清理索引） |
| V34 | `create_system_settings`（Admin 可调 Tier-2 Agent 运行时旋钮基础表与初始 21 项 seed） |
| V35 | `add_skill_delivery_guard_settings`（新增 Skill 激活相关性与非 plan 准备型交付兜底 4 项运行时旋钮） |
| V36 | `add_tool_gate_recovery_settings`（新增 Tool Gate Recovery 6 项运行时旋钮） |

# AGENTS.md

本文件是 AI 编码 Agent 处理 **ai-chat-service**（Java 业务服务）时的权威指导文档。
开始任何修改前请先阅读本文件。每当架构、技术栈或规范发生变化时，必须同步更新本文件。

---

## 项目概述

本服务是整个 AI 聊天系统的**业务与持久化核心层**，负责：

- 用户注册、登录、JWT 签发与刷新
- 会话（Conversation）和消息（Message）的 CRUD 与持久化
- **匿名用户消息额度的服务端持久化**（按设备 UUID 跟踪，登录后可迁移）
- **用户自定义 Agent Skills 的存储与 CRUD**（`user_skills` 表，支持启用/禁用；Python 通过内部接口按 user_id 拉取已启用列表）
- **用户 API Key 配置的加密存储与管理**（`user_api_configs` 表，AES-256-GCM 加密；Python 通过内部接口获取激活配置；保存后异步触发 Python 缓存失效）
- 向 Flutter 客户端和 `ai-chat-agent`（Python）提供 REST API
- 所有业务数据的存储（PostgreSQL）

---

## 系统位置

```
Flutter（移动端）
    |-- HTTP/REST --> [本服务] ai-chat-service（端口 8080）
                         ^
                         |-- 内部 REST <-- ai-chat-agent（Python，端口 8001）
```

---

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

---

## 目录结构

```
ai-chat-service/
├── AGENTS.md
├── pom.xml
├── mvnw / mvnw.cmd
├── src/
│   ├── main/
│   │   ├── java/org/jim/aichatservice/
│   │   │   ├── AiChatServiceApplication.java
│   │   │   ├── user/                   # 用户域
│   │   │   │   ├── User.java           # 实体
│   │   │   │   ├── UserRepository.java
│   │   │   │   ├── UserService.java
│   │   │   │   └── UserController.java
│   │   │   ├── conversation/           # 会话与消息域
│   │   │   │   ├── Conversation.java
│   │   │   │   ├── Message.java
│   │   │   │   ├── ConversationRepository.java
│   │   │   │   ├── MessageRepository.java
│   │   │   │   ├── ConversationService.java
│   │   │   │   └── ConversationController.java
│   │   │   ├── auth/                   # 认证域
│   │   │   │   ├── AuthController.java # register / login / refresh / validate / change-password / delete-account
│   │   │   │   ├── AuthService.java
│   │   │   │   ├── TokenService.java
│   │   │   │   ├── JwtFilter.java
│   │   │   │   ├── RefreshToken.java
│   │   │   │   ├── RefreshTokenRepository.java
│   │   │   │   └── dto/
│   │   │   │       ├── AuthResponse.java
│   │   │   │       ├── LoginRequest.java
│   │   │   │       ├── RegisterRequest.java
│   │   │   │       ├── RefreshRequest.java
│   │   │   │       ├── ValidateRequest.java   # 内部验证请求（空 body，通过 Header 传 JWT）
│   │   │   │       ├── ValidateResponse.java  # {userId, username, role}
│   │   │   │       └── DeleteAccountRequest.java  # {password}

│   │   │   ├── quota/                  # 匿名额度域
│   │   │   │   ├── AnonymousQuota.java         # 实体（device_id → message_count）
│   │   │   │   ├── AnonymousQuotaRepository.java
│   │   │   │   ├── QuotaService.java
│   │   │   │   ├── QuotaController.java        # GET /get, POST /increment, POST /transfer
│   │   │   │   └── dto/
│   │   │   │       ├── QuotaGetRequest.java
│   │   │   │       ├── QuotaIncrementRequest.java
│   │   │   │       ├── QuotaTransferRequest.java
│   │   │   │       └── QuotaResponse.java
│   │   │   ├── mcp/                    # MCP 服务器配置域
│   │   │   │   ├── McpServerConfig.java        # 实体（user_id → name + url）
│   │   │   │   ├── McpServerConfigRepository.java
│   │   │   │   ├── McpServerConfigService.java
│   │   │   │   ├── McpServerConfigController.java   # 用户端 CRUD + 批量导入
│   │   │   │   ├── McpServerInternalController.java # Python 内部接口（内部 JWT 鉴权）
│   │   │   │   └── dto/
│   │   │   │       ├── McpServerCreateRequest.java
│   │   │   │       ├── McpServerDeleteRequest.java
│   │   │   │       ├── McpServerToggleRequest.java
│   │   │   │       ├── McpServerImportRequest.java
│   │   │   │       ├── McpServerImportResponse.java
│   │   │   │       ├── McpServerInspectRequest.java
│   │   │   │       ├── McpServerInspectResponse.java
│   │   │   │       ├── McpServerResponse.java
│   │   │   │       ├── McpServerListResponse.java
│   │   │   │       └── McpServerInternalListResponse.java
│   │   │   ├── skills/                 # 用户 Agent Skills 域
│   │   │   │   ├── UserSkill.java              # 实体（user_id → name + description + body + enabled）
│   │   │   │   ├── UserSkillRepository.java
│   │   │   │   ├── UserSkillService.java
│   │   │   │   ├── UserSkillController.java         # 用户端 CRUD：/create /list /update /delete /toggle
│   │   │   │   ├── UserSkillInternalController.java # Python 内部接口：/internal/list
│   │   │   │   └── dto/
│   │   │   │       ├── UserSkillCreateRequest.java
│   │   │   │       ├── UserSkillUpdateRequest.java
│   │   │   │       ├── UserSkillDeleteRequest.java
│   │   │   │       ├── UserSkillToggleRequest.java
│   │   │   │       ├── UserSkillResponse.java
│   │   │   │       ├── UserSkillListResponse.java
│   │   │   │       └── UserSkillInternalListResponse.java
│   │   │   ├── apiconfig/              # 用户 API Key 配置域
│   │   │   │   ├── crypto/
│   │   │   │   │   ├── ApiKeyEncryptionConfig.java  # AES-256-GCM AesBytesEncryptor Bean
│   │   │   │   │   └── ApiKeyEncryptor.java         # encrypt/decrypt/mask 封装
│   │   │   │   ├── UserApiConfig.java              # 实体（user_id → provider + encryptedApiKey + label + model + baseUrl + active + needsUpdate）
│   │   │   │   ├── UserApiConfigRepository.java
│   │   │   │   ├── UserApiConfigService.java        # CRUD + 加密 + @Async 触发 Python 缓存失效
│   │   │   │   ├── UserApiConfigController.java     # 用户端：/create /update /list /activate /delete /active
│   │   │   │   ├── UserApiConfigInternalController.java # Python 内部：/internal/active /internal/by-id /internal/flag-needs-update
│   │   │   │   └── dto/
│   │   │   │       ├── UserApiConfigCreateRequest.java
│   │   │   │       ├── UserApiConfigUpdateRequest.java
│   │   │   │       ├── UserApiConfigByIdRequest.java
│   │   │   │       ├── UserApiConfigActivateRequest.java
│   │   │   │       ├── UserApiConfigDeleteRequest.java
│   │   │   │       ├── UserApiConfigResponse.java
│   │   │   │       ├── UserApiConfigListResponse.java
│   │   │   │       ├── UserApiConfigInternalResponse.java
│   │   │   │       └── UserApiConfigFlagRequest.java
│   │   │   └── config/                 # 配置
│   │   │       ├── AgentClientConfig.java  # RestClient Bean（调 Python inspect 接口）
│   │   │       ├── SecurityConfig.java
│   │   │       ├── JacksonConfig.java
│   │   │       ├── JpaConfig.java
│   │   │       └── WebConfig.java
│   │   │   └── websearch/              # 用户网络搜索 API Key 配置域
│   │   │       ├── UserSearchConfig.java              # 实体（user_id → provider + encryptedApiKey + active + timestamps）
│   │   │       ├── UserSearchConfigRepository.java
│   │   │       ├── UserSearchConfigService.java       # CRUD（upsert-by-provider）+ AES-256-GCM 加密 + @Async 触发 Python 缓存失效
│   │   │       ├── UserSearchConfigController.java    # 用户端：/save /list /activate /deactivate /delete /active
│   │   │       ├── UserSearchConfigInternalController.java # Python 内部接口：/internal/active
│   │   │       └── dto/
│   │   │           ├── UserSearchConfigSaveRequest.java    # provider（tavily/brave/serper）+ apiKey
│   │   │           ├── UserSearchConfigActivateRequest.java
│   │   │           ├── UserSearchConfigDeleteRequest.java
│   │   │           ├── UserSearchConfigResponse.java       # 脱敏 maskedApiKey
│   │   │           ├── UserSearchConfigListResponse.java
│   │   │           └── UserSearchConfigInternalResponse.java  # 明文 apiKey
│   │   └── resources/
│   │       ├── application.yml                 # 主配置（YAML）
│   │       ├── application-local.properties    # 本地开发配置（不提交）
│   │       └── db/migration/                   # Flyway 迁移脚本
│   │           ├── V1__create_users.sql
│   │           ├── V2__create_anonymous_quota.sql
│   │           ├── V3__create_mcp_server_configs.sql
│   │           └── V4__create_user_skills.sql
│   │           └── V5__create_user_api_configs.sql
│   │           └── V6__add_supports_vision_column.sql
│   │           └── V7__add_mcp_requires_auth.sql
│   │           └── V8__create_user_memories.sql
│   │           └── V9__create_marketplace_tables.sql
│   │           └── V10__multi_apikey_per_provider.sql
│   │           ├── V11__add_amap_navigation_market_items.sql  # 扩展市场：高德导航 Skill seed 数据
│   │           ├── V12__create_user_search_configs.sql  # 用户网络搜索 API Key 配置表（UNIQUE(user_id, provider)，AES-256-GCM 加密存储）
│   │           ├── V13__add_client_tools_skills.sql  # 扩展市场：更新 amap-navigation skill_body（改用 client__launch_url）；新增 phone-call / sms / web-browser / app-launcher 四个 Skill 条目
│   │           └── V14__add_is_builtin_to_marketplace_items.sql  # marketplace_items 添加 is_builtin 列；标记 5 个内置 client-tool skills│   │           └── V15__create_subscriptions.sql  # user_subscriptions + push_notification_contents 两张表；支持站内信推送│   └── test/
│       └── java/org/jim/aichatservice/
│           ├── user/
│           ├── conversation/
│           ├── auth/
│           ├── quota/
│           ├── mcp/
│           └── skills/
└── .env.example                        # 环境变量示例（提交此文件）
```

---

## 开发环境启动

```bash
# 启动服务（需要本地 PostgreSQL 或 Docker）
./mvnw spring-boot:run

# 运行所有测试
./mvnw test

# 仅运行单元测试
./mvnw test -Dgroups=unit

# 仅运行集成测试（需要 Docker，用于 Testcontainers）
./mvnw test -Dgroups=integration

# 构建可执行 JAR
./mvnw package -DskipTests
```

---

## 环境变量

| 变量名 | 必填 | 说明 |
|---|---|---|
| `DB_URL` | 是 | PostgreSQL 连接 URL，如 `jdbc:postgresql://localhost:5432/aichat` |
| `DB_USERNAME` | 是 | 数据库用户名 |
| `DB_PASSWORD` | 是 | 数据库密码 |
| `JWT_SECRET` | 是 | JWT 签名密钥（至少 256 位） |
| `JWT_ACCESS_EXPIRY_MINUTES` | 否 | 访问令牌有效期（分钟），默认 15 |
| `JWT_REFRESH_EXPIRY_DAYS` | 否 | 刷新令牌有效期（天），默认 7 |
| `INTERNAL_JWT_SECRET` | 是 | 与 ai-chat-agent 内部通信的共享密钥 |
| `API_KEY_ENCRYPTION_SECRET` | 是 | AES-256-GCM 加密用户 API Key 的密钥（Base64 32 字节） |

所有环境变量通过 `.env` 文件或系统环境变量加载，`.env` 文件不提交到版本控制。
提交 `.env.example` 作为配置模板。

---

## 编码规范

### 包结构

领域驱动，每个业务域独立一个包，同一域内包含实体、Repository、Service、Controller：

```
org.jim.aichatservice.<domain>/
  <Domain>.java            # JPA 实体
  <Domain>Repository.java  # Spring Data Repository
  <Domain>Service.java     # 业务逻辑
  <Domain>Controller.java  # REST 控制器
  dto/                     # 请求/响应 DTO
```

### REST 规范

- 所有端点使用版本前缀：`/api/v1/...`
- 使用 `@RestController` + `@RequestMapping("/api/v1/<domain>")`
- **默认使用 POST 请求**；仅幂等查询类接口可使用 GET，其余 PUT/DELETE/PATCH 均不使用
- **所有请求参数必须封装为 Request 对象**，禁止在方法签名中直接使用 `@RequestParam` 传散参数
- **所有响应必须封装为 Response 对象**，再包裹进 `ApiResponse<T>` 返回
- 返回统一响应体：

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

### Auth API（认证）

| 端点 | 方法 | 鉴权 | 说明 |
|---|---|---|---|
| `/api/v1/auth/register` | POST | 无 | 注册并签发 JWT |
| `/api/v1/auth/login` | POST | 无 | 登录并签发 JWT |
| `/api/v1/auth/refresh` | POST | 无 | 用 refresh token 换取新 access token |
| `/api/v1/auth/validate` | POST | JWT（Header） | Python 内部校验 JWT 有效性，返回 `{userId, username, role}` |
| `/api/v1/auth/change-password` | POST | JWT | 修改密码：校验 `currentPassword`，更新哈希，**吊销该用户所有 refresh token** |
| `/api/v1/auth/delete-account` | POST | JWT | 永久删除账号（需 `password` 确认），级联删除所有关联数据 |

- `change-password` 请求体：`{currentPassword, newPassword}`（newPassword ≥ 8 字符）
- 密码更新后其他设备的 refresh token 全部失效，下次刷新时由客户端 `AuthInterceptor` 自动退出
- `delete-account` 级联删除：`refresh_tokens`、`mcp_server_configs`、`user_skills`、`user_api_configs`（`ON DELETE CASCADE`）

### Quota API（匿名额度）

| 端点 | 方法 | 鉴权 | 说明 |
|---|---|---|---|
| `/api/v1/quota/anonymous/get` | POST | 无 | 按 `deviceId` 获取当前计数，不存在则创建（初始值 0）|
| `/api/v1/quota/anonymous/increment` | POST | 无 | 按 `deviceId` 将计数 +1 |
| `/api/v1/quota/anonymous/transfer` | POST | 无 | 将设备计数迁移至认证会话（设备计数重置为 0），返回迁移的数量 |

- 所有 Quota 端点无需 JWT，由 `SecurityConfig` 中 `anyRequest().permitAll()` 放行
- `deviceId` 为 Flutter 端生成的 UUID v4，存储在 `flutter_secure_storage`
- 次数限制的**执行**由 Flutter 前端负责；Java 侧只做存储，不做拦截

### MCP API（用户 MCP 服务器配置）

| 端点 | 方法 | 鉴权 | 说明 |
|---|---|---|---|
| `/api/v1/mcp/servers/create` | POST | JWT | 创建一条 MCP 服务器配置（`requiresAuth` 可选，默认 false）|
| `/api/v1/mcp/servers/list` | POST | JWT | 查询当前用户所有配置（含 `requiresAuth` 字段）|
| `/api/v1/mcp/servers/delete` | POST | JWT | 删除指定配置（by id） |
| `/api/v1/mcp/servers/toggle` | POST | JWT | 启用/禁用某条配置 |
| `/api/v1/mcp/servers/import` | POST | JWT | 批量导入标准 JSON 格式（仅 HTTP 类型） |
| `/api/v1/mcp/servers/inspect` | POST | JWT | 连接 MCP server 并返回 tools/resources/prompts（转发给 Python inspect 接口） |
| `/api/v1/mcp/internal/servers/list` | POST | 内部 JWT | Python 专用：按 user_id 返回已启用的配置列表（含 id、name、url） |

- 用户端接口通过 `@AuthenticationPrincipal User` 获取当前用户，不接受外传 userId
- 内部接口通过 `Authorization: Bearer <internal_jwt>` + `X-User-Id` header 鉴权
- MCP 仅支持 Streamable HTTP transport（移动端用户无法运行本地命令）
- `mcp_server_configs` 表有 `(user_id, name)` 唯一约束，重名时 create 抛 400
- `requiresAuth` 默认 `false`；`true` 时 Python 将该服务器的 tool prefix 加入授权必需集合，Agent 调用工具前需先通过 `request_authorization` 取得用户同意

### Skills API（用户 Agent Skills）

| 端点 | 方法 | 鉴权 | 说明 |
|---|---|---|---|
| `/api/v1/skills/create` | POST | JWT | 创建一条 skill（name 不可重复，pattern `^[a-z][a-z0-9-]*$`，最长 64 字符） |
| `/api/v1/skills/list` | POST | JWT | 查询当前用户所有 skills |
| `/api/v1/skills/update` | POST | JWT | 更新 description / body（name 不可修改） |
| `/api/v1/skills/delete` | POST | JWT | 删除指定 skill（by id） |
| `/api/v1/skills/toggle` | POST | JWT | 启用/禁用某条 skill |
| `/api/v1/skills/internal/list` | POST | 内部 JWT | Python 专用：按 `X-User-Id` 返回已启用的 skills（含 name、description、body） |

- `user_skills` 表有 `(user_id, name)` 唯一约束，重名时 create 抛 400
- `name` 不可变，update 只允许修改 `description` / `body`
- 内部接口通过 `Authorization: Bearer <internal_jwt>` + `X-User-Id` header 鉴权（与 MCP 内部接口模式一致）
- SecurityConfig：`/api/v1/skills/internal/**` → `permitAll()`（内部鉴权在 Controller 完成），`/api/v1/skills/**` → `authenticated()`

### ApiConfig API（用户 API Key 配置）

| 端点 | 方法 | 鉴权 | 说明 |
|---|---|---|---|
| `/api/v1/apiconfig/create` | POST | JWT | 新建一条 API Key 配置（不自动激活；同一供应商可创建多条；保存后异步触发 Python 缓存失效） |
| `/api/v1/apiconfig/update` | POST | JWT | 按 id 更新配置（null 字段保留原值，不影响激活状态） |
| `/api/v1/apiconfig/list` | POST | JWT | 查询当前用户所有 API Key 配置（返回脱敏 key，不返回明文） |
| `/api/v1/apiconfig/activate` | POST | JWT | 激活指定配置（by id），其余自动取消激活 |
| `/api/v1/apiconfig/delete` | POST | JWT | 删除指定配置（by id） |
| `/api/v1/apiconfig/active` | POST | JWT | 返回当前用户激活的配置（by JWT 获取 userId，脱敏） |
| `/api/v1/apiconfig/internal/active` | POST | 内部 JWT | Python 专用：返回激活配置的**明文 API Key**（含 provider/model/baseUrl） |
| `/api/v1/apiconfig/internal/by-id` | POST | 内部 JWT | Python 专用：按 configId 返回指定配置的明文（校验所有权），用于会话级 API Key 覆盖 |
| `/api/v1/apiconfig/internal/flag-needs-update` | POST | 内部 JWT | Python 专用：将激活配置的 `needs_update` 设为 true（API Key 被 provider 拒绝时调用） |

- `user_api_configs` 表**无** `(user_id, provider)` 唯一约束，同一供应商可创建多条配置；`active` 标志选定当前启用项；V10 迁移已删除旧约束并将 `display_name` 重命名为 `label`
- 支持的供应商：`deepseek`、`openai`、`anthropic`、`google`、`custom`
- `supportsVision` 可选 Boolean 字段：创建时默认 true，更新时 null 表示保留原值
- API Key 使用 `AesBytesEncryptor`（AES-256-GCM，12-byte 随机 IV）加密存储；密钥来自 `apikey.encryption.secret`（Base64 32-byte，对应环境变量 `API_KEY_ENCRYPTION_SECRET`）
- `needsUpdate = true` 时 Flutter 客户端在配置列表及聊天界面显示告警 banner，提醒用户更新 API Key
- 内部接口通过 `Authorization: Bearer <internal_jwt>` + `X-User-Id` header 鉴权（与 MCP/Skills 内部接口模式一致）
- SecurityConfig：`/api/v1/apiconfig/internal/**` → `permitAll()`（内部鉴权在 Controller 完成），`/api/v1/apiconfig/**` → `authenticated()`
- 保存配置后通过 `@Async` + Spring `agentRestClient`（复用已有 Bean）调用 Python `POST /api/v1/apiconfig/cache/invalidate` 清除缓存，失败时仅记录日志不阻断主流程

### Controller 代码规范

每个域下单独维护 `AGENTS.md`（见各包目录），但所有 Controller 须遵循以下统一格式：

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
1. 类注解顺序：`@Slf4j` → `@RestController` → `@RequestMapping` → `@RequiredArgsConstructor`
2. 依赖注入仅通过构造器（Lombok `@RequiredArgsConstructor`），禁止 `@Autowired` 字段注入
3. 每个方法只做一件事：调用 Service，包裹响应，返回
4. 方法体禁止出现业务逻辑（条件判断、数据转换等），全部下沉到 Service
5. 每个请求对应独立 `XxxRequest` record/class，每个响应对应独立 `XxxResponse` record/class
6. DTO 统一放在域包下的 `dto/` 子包中

### 数据库迁移

所有 Schema 变更必须通过 Flyway 脚本管理，命名规范：`V{版本}__{描述}.sql`。
JPA 实体注解中 `spring.jpa.hibernate.ddl-auto` 在生产环境必须设置为 `validate`，开发环境也使用 `validate`（`application.yml`）。所有 Schema 变更统一由 Flyway 管理，Hibernate 只做校验。

### 错误处理

使用 `@RestControllerAdvice` 全局统一处理异常，禁止将堆栈信息暴露给客户端：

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

---

## 日志规范

使用 SLF4J + Logback，日志内容使用英文，不含特殊符号或 emoji：

```java
log.info("Message saved, conversationId={} messageId={}", conversationId, messageId);
log.warn("JWT validation failed, reason={}", reason);
log.error("Database operation failed, operation={}", operation, ex);
```

禁止在日志中输出完整 JWT 或用户密码。

---

## 测试要求

- 每个 Service 方法必须有 JUnit 5 + Mockito 单元测试
- 每个 REST 端点必须有集成测试（使用 `@SpringBootTest` + Testcontainers PostgreSQL）
- 使用 `@Tag("unit")` 和 `@Tag("integration")` 区分测试类型
- 运行 `./mvnw test` 全部通过后方可提交

---

## 安全规范

- JWT 访问令牌有效期 15 分钟，刷新令牌有效期 7 天
- 用户密码使用 BCrypt 哈希存储，禁止明文存储
- 内部服务调用（来自 ai-chat-agent）使用独立的 JWT 密钥（`INTERNAL_JWT_SECRET`）验证，与用户 JWT 密钥完全隔离
- 禁止在任何响应体中返回密码字段

### 鉴权架构原则

**鉴权在过滤器层统一完成，业务层（Service）无需也不应做任何鉴权判断。**

#### JwtFilter 行为

- 请求无 `Authorization` header → 直接放行，交由 Spring Security 的授权规则处理（公开接口正常通过，`authenticated()` 接口被 `authenticationEntryPoint` 拒绝）
- 请求携带 token 但 token 无效（过期、篡改等）→ **立即返回 401 JSON 响应，不再继续过滤链**；客户端应据此发起 token 刷新
- 请求携带有效 token → 解析用户信息，写入 `SecurityContextHolder`，放行请求
- **内部接口路径豁免**（`shouldNotFilter`）：`/api/v1/mcp/internal/**`、`/api/v1/skills/internal/**`、`/api/v1/apiconfig/internal/**` 直接跳过 `JwtFilter`，由 Controller 层自行验证内部 JWT（`INTERNAL_JWT_SECRET`）。若不豁免，Python 用内部 JWT 访问这些接口时会因 secret 不匹配被 `JwtFilter` 拦截返回 401。

**注意**：`JwtFilter` 和 `SecurityConfig` 中写 JSON 响应均须注入 Spring 管理的 `ObjectMapper` Bean（由 `JacksonConfig` 声明，已注册 `JavaTimeModule`），**禁止** `new ObjectMapper()`，否则无法序列化 `ApiResponse.timestamp`（`java.time.Instant` 类型）。

#### SecurityConfig 授权规则

```
/api/v1/auth/**           → permitAll()    # 注册 / 登录 / 刷新，无需认证
/api/v1/quota/**          → permitAll()    # 匿名额度接口，设备身份
/api/v1/mcp/internal/**   → permitAll()    # Python 内部接口，由内部 JWT 在 Controller 内校验
/api/v1/mcp/**            → authenticated() # 用户端 MCP 接口，必须携带有效用户 JWT
anyRequest                → permitAll()    # 其余接口暂时开放（后续按需收紧）
```

- `authenticationEntryPoint` 统一返回 `ApiResponse.error("Authentication required")`（JSON 格式，HTTP 401），不返回 HTML 重定向
- **禁止在 Service 层抛出 `UnauthorizedException` 来替代过滤器层的鉴权**；`UnauthorizedException` 仅用于业务性鉴权失败（如内部 JWT 校验、密码错误）
- Controller 方法通过 `@AuthenticationPrincipal User user` 获取当前用户；此时 `user` 必然非 null（由过滤器保证），无需额外 null 检查
- **`JwtFilter.shouldNotFilter`** 豁免路径：`/api/v1/mcp/internal/**`、`/api/v1/skills/internal/**`、`/api/v1/apiconfig/internal/**`、**`/api/v1/memory/internal/**`**

#### 前端对接约定

- Java 返回 401 时，Flutter 的 `AuthInterceptor` 自动用 refresh token 续签，续签成功后重试原请求
- 续签失败则清除所有本地 token，用户状态变为未登录

---

### Memory API（用户长期记忆）

| 端点 | 方法 | 鉴权 | 说明 |
|---|---|---|---|
| `/api/v1/memory/list` | POST | JWT | 列出当前用户的所有记忆（可选 `memoryType` 过滤）|
| `/api/v1/memory/delete` | POST | JWT | 按 UUID 删除单条记忆 |
| `/api/v1/memory/clear` | POST | JWT | 清除当前用户的所有记忆 |
| `/api/v1/memory/internal/put` | POST | 内部 JWT | Python 写入/更新记忆（含向量 embedding）|
| `/api/v1/memory/internal/get` | POST | 内部 JWT | Python 精确查询单条记忆 |
| `/api/v1/memory/internal/search` | POST | 内部 JWT | Python 三层检索（向量→关键字→最近）|
| `/api/v1/memory/internal/list` | POST | 内部 JWT | Python 列出某类型记忆 |
| `/api/v1/memory/internal/delete` | POST | 内部 JWT | Python 删除指定键记忆 |

- **5 种记忆类型**：`profile`（单例 merge）、`note`（集合 insert）、`episodic`（时间线事件）、`procedural`（行为规则，`ProfileMemoryNotifier` 合并写入）、`summary`（每个 thread 一条摘要）
- **容量限制**：notes ≤ 500、episodic ≤ 200、procedural ≤ 50；超限时驱逐最旧条目
- **Embedding**：存储为 `float8[]` 原生数组（不依赖 pgvector 扩展），`embedding_dims INT` 列过滤维度不匹配的查询；相似度通过 PL/pgSQL `cosine_similarity(float8[], float8[])` 函数计算
- **Schema**：`V8__create_user_memories.sql`，唯一约束 `(user_id, memory_type, namespace, mem_key)`
- **SecurityConfig**：`/api/v1/memory/internal/**` → `permitAll()`（内部 JWT 在 Controller 校验），`/api/v1/memory/**` → `authenticated()`
- **JwtFilter 豁免**：`/api/v1/memory/internal/`

---

### WebSearch API（用户网络搜索 API Key 配置）

| 端点 | 方法 | 鉴权 | 说明 |
|---|---|---|---|
| `/api/v1/websearch/save` | POST | JWT | 保存（upsert）搜索 API Key（同一供应商已存在则更新）；自动激活并通知 Python 缓存失效 |
| `/api/v1/websearch/list` | POST | JWT | 查询当前用户所有搜索配置（key 脱敏）|
| `/api/v1/websearch/activate` | POST | JWT | 激活指定配置（by id），其余自动取消激活 |
| `/api/v1/websearch/deactivate` | POST | JWT | 取消所有激活（恢复使用 DuckDuckGo / 服务器默认）|
| `/api/v1/websearch/delete` | POST | JWT | 删除指定配置（by id）|
| `/api/v1/websearch/active` | POST | JWT | 返回当前激活的搜索配置（key 脱敏），无激活则返回 null |
| `/api/v1/websearch/internal/active` | POST | 内部 JWT | Python 专用：返回激活配置的**明文 API Key** |

- `user_search_configs` 表有 `(user_id, provider)` 唯一约束，同一供应商只保留一条；upsert 语义（save 时更新已存在条目）
- 支持的供应商：`tavily`、`brave`、`serper`；DuckDuckGo 为免费默认值，不存储在数据库
- API Key 使用 `AesBytesEncryptor`（AES-256-GCM）加密存储，复用 `ApiKeyEncryptor` Bean
- **Schema**：`V12__create_user_search_configs.sql`
- **SecurityConfig**：`/api/v1/websearch/internal/**` → `permitAll()`，`/api/v1/websearch/**` → `authenticated()`
- **JwtFilter 豁免**：`/api/v1/websearch/internal/`
- 保存后通过 `@Async` + `agentRestClient` 调用 Python `POST /api/v1/websearch/cache/invalidate` 清除缓存，失败时仅记录日志

---

### Subscription & Notification API（订阅推送 / 站内信）

| 端点 | 方法 | 鉴权 | 说明 |
|---|---|---|---|
| `/api/v1/subscriptions/create` | POST | JWT | 创建定时推送订阅（name/prompt/frequency/hourUtc/minuteUtc/utcOffsetHours/dayOfWeek）|
| `/api/v1/subscriptions/list` | POST | JWT | 查询当前用户所有订阅 |
| `/api/v1/subscriptions/update` | POST | JWT | 更新订阅（按 id）|
| `/api/v1/subscriptions/delete` | POST | JWT | 删除订阅（按 id）|
| `/api/v1/subscriptions/toggle` | POST | JWT | 启用/禁用订阅（按 id）|
| `/api/v1/subscriptions/internal/create` | POST | 内部 JWT | Python Agent 工具调用：用 X-User-Id 创建订阅 |
| `/api/v1/notification/inbox/list` | POST | JWT | 分页列出站内信（默认每页 20 条，可选 page 参数）|
| `/api/v1/notification/inbox/detail` | POST | JWT | 获取单条站内信详情（自动标记已读）|
| `/api/v1/notification/inbox/read` | POST | JWT | 标记单条已读（按 id）|
| `/api/v1/notification/inbox/read-all` | POST | JWT | 标记所有已读 |

- **`user_subscriptions`** 表：id, user_id→users(CASCADE), name(100), prompt(TEXT), frequency(DAILY/WEEKLY), day_of_week, hour_utc(0-23), minute_utc(0-59), enabled, last_executed_at, next_execute_at, created_at；UNIQUE(user_id, name)
- **`push_notification_contents`** 表：id, subscription_id→subscriptions(SET NULL), user_id→users(CASCADE), title(200), content(TEXT), citations(JSONB default '[]'), is_read, created_at
- **SubscriptionScheduler**：`@Scheduled(fixedDelay=60_000)` `tick()` 查询 `next_execute_at <= now LIMIT 50`；`@Async executeSubscriptionAsync()` 先提前推进 `next_execute_at` 防重复执行，再调用 Python `POST /api/v1/subscriptions/execute`（90s 超时专用 Bean `subscriptionAgentRestClient`），解析 `{title, content, citations}` 写入 inbox
- **SecurityConfig**：`/api/v1/subscriptions/internal/**` → `permitAll()`；`/api/v1/subscriptions/**` + `/api/v1/notification/**` → `authenticated()`
- **JwtFilter 豁免**：`/api/v1/subscriptions/internal/`
- **Flyway**：V15 迁移

---

### Marketplace API（扩展市场）

| 端点 | 方法 | 鉴权 | 说明 |
|---|---|---|---|
| `/api/v1/marketplace/list` | POST | 无 | 分页列出扩展（支持 itemType/categoryId/keyword/sortBy 过滤）|
| `/api/v1/marketplace/featured` | POST | 无 | 返回精选推荐（最多 10 条）|
| `/api/v1/marketplace/categories` | POST | 无 | 返回所有分类（可按 itemType 过滤）|
| `/api/v1/marketplace/detail` | POST | 无（已登录返回用户状态） | 返回扩展详情；已登录时附带 `installed`/`userRating` 字段 |
| `/api/v1/marketplace/registries` | POST | 无 | 返回第三方市场注册表列表 |
| `/api/v1/marketplace/install` | POST | JWT | 一键安装扩展（委托给 McpServerConfigService 或 UserSkillService）|
| `/api/v1/marketplace/uninstall` | POST | JWT | 取消追踪安装记录（不删除用户已配置的 MCP/Skill）|
| `/api/v1/marketplace/rate` | POST | JWT | 提交或更新评分（1–5），原子更新 ratingSum/ratingCount |
| `/api/v1/marketplace/admin/items/create` | POST | ADMIN JWT | 创建市场条目 |
| `/api/v1/marketplace/admin/items/update` | POST | ADMIN JWT | 更新市场条目 |
| `/api/v1/marketplace/admin/items/delete` | POST | ADMIN JWT | 删除市场条目 |
| `/api/v1/marketplace/admin/categories/create` | POST | ADMIN JWT | 创建分类 |
| `/api/v1/marketplace/admin/categories/update` | POST | ADMIN JWT | 更新分类 |
| `/api/v1/marketplace/admin/categories/delete` | POST | ADMIN JWT | 删除分类 |
| `/api/v1/marketplace/admin/registries/create` | POST | ADMIN JWT | 创建第三方市场注册表 |
| `/api/v1/marketplace/admin/registries/update` | POST | ADMIN JWT | 更新第三方市场注册表 |
| `/api/v1/marketplace/admin/registries/delete` | POST | ADMIN JWT | 删除第三方市场注册表 |

- `itemType`：`'MCP'` 或 `'SKILL'`，存储为 VARCHAR，不使用数据库 ENUM
- `status`：`'ACTIVE'` 或 `'INACTIVE'`，发布状态控制；list/detail 接口仅返回 `ACTIVE` 条目
- 分类存 5 张表：`marketplace_categories`、`marketplace_items`、`marketplace_ratings`、`marketplace_installs`、`marketplace_registries`（V9 Flyway 迁移）
- tags 以逗号分隔的 `VARCHAR(500)` 存储，Service 层解析为 `List<String>` 返回给客户端
- `installCount`/`ratingSum`/`ratingCount` 为非规范化计数，使用 `@Modifying @Query` 原子更新，避免行锁竞争
- `MarketplaceInstall` 表有 `(user_id, item_id)` 唯一约束，防止重复安装计数
- `MarketplaceRating` 表有 `(user_id, item_id)` 唯一约束，评分为 upsert 语义
- `SecurityConfig`：`/api/v1/marketplace/admin/**` → `hasRole("ADMIN")`；`install`/`uninstall`/`rate` → `authenticated()`；其余 `browse` 端点 → `permitAll()`
- 安装逻辑：委托给已有 `McpServerConfigService.create()` / `UserSkillService.create()`，复用校验逻辑
- Seed 数据（V9 脚本）：9 个内置分类 + 3 个第三方注册表（Smithery、Glama、mcp.run）

---

## API 版本管理

所有 REST 端点统一版本前缀：`/api/v1/...`
破坏性变更需升级版本号，先废弃后删除。

---

## 嵌套 AGENTS.md 规范

本项目遵循 [agents.md](https://agents.md/) 开放格式。所有子模块或包层级的补充规范文档，必须遵守以下约定：

- **文件名固定为 `AGENTS.md`**，禁止使用其他名称（如 `STANDARDS.md`、`RULES.md`、`CONTROLLER_STANDARDS.md` 等）
- 文件放置在对应包或目录下，Agent 会自动按目录树向上查找，读取距离被编辑文件最近的 `AGENTS.md`
- 嵌套 `AGENTS.md` 只写该层级的**补充规范**，不重复父级已有内容
- 内容使用**中文**，与项目主文档语言一致
- 当前已有的嵌套文档：

| 路径 | 作用 |
|---|---|
| `src/main/java/org/jim/aichatservice/AGENTS.md` | Controller 层统一代码格式规范 |

新增子模块时，如有额外约定（超出本文件范围），在对应包目录下新建 `AGENTS.md` 补充说明。

---

## 如何保持本文件更新

**发生以下任何变更时，必须同步更新本文件：**

- 新增或修改 REST 端点（包括 Schema 变更）
- 新增 Flyway 迁移脚本（更新目录结构说明）
- 新增环境变量
- 依赖包发生重大变更（Spring Boot 升级等）
- 目录结构或包结构发生变化
- 与其他服务的通信协议发生变化

---

## Git 提交规范

提交信息使用英文，祈使语气：

```
add conversation history endpoint GET /api/v1/conversations/{id}/messages
fix jwt refresh token expiry not persisted to database
add flyway migration V4 for message metadata column
```

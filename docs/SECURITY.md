# 安全规范

## 基本安全规则

- JWT 访问令牌有效期 15 分钟，刷新令牌有效期 7 天
- 用户密码使用 BCrypt 哈希存储，**禁止明文存储**
- 内部服务调用（来自 ai-chat-agent）使用独立的 JWT 密钥（`INTERNAL_JWT_SECRET`），与用户 JWT 密钥完全隔离
- **禁止**在任何响应体中返回密码字段

## AES-256-GCM 加密

API Key 和搜索 API Key 使用 `AesBytesEncryptor`（AES-256-GCM，12-byte 随机 IV）加密存储：
- 密钥来自 `apikey.encryption.secret`（Base64 32-byte，对应环境变量 `API_KEY_ENCRYPTION_SECRET`）
- 封装于 `apiconfig/crypto/ApiKeyEncryptor`（`encrypt/decrypt/mask` 方法）
- `websearch` 域复用同一 `ApiKeyEncryptor` Bean

## 鉴权架构原则

**鉴权在过滤器层统一完成，业务层（Service）无需也不应做任何鉴权判断。**

- Controller 通过 `@AuthenticationPrincipal User user` 获取当前用户；此时 `user` 必然非 null，无需额外检查
- **禁止**在 Service 层抛出 `UnauthorizedException` 替代过滤器鉴权；该异常仅用于业务性失败（内部 JWT 校验、密码错误）

## JwtFilter 行为

| 场景 | 处理方式 |
|---|---|
| 无 `Authorization` header | 直接放行，由 SecurityConfig 授权规则决定是否允许 |
| token 无效（过期/篡改） | **立即返回 401 JSON 响应**，不继续过滤链；客户端发起 token 刷新 |
| token 有效 | 解析用户信息，写入 `SecurityContextHolder`，放行 |
| 内部接口路径 | `shouldNotFilter` 豁免（见下表），由 Controller 自行验证内部 JWT |

**`shouldNotFilter` 豁免路径**（Python 使用内部 JWT 访问，不能走用户 JWT 验证）：
- `JwtFilter` 使用正则 `^/api/v1/[^/]+/internal(?:/.*)?$` 跳过用户 JWT 校验，覆盖 `/api/v1/mcp/internal/**`、`/api/v1/skills/internal/**`、`/api/v1/marketplace/internal/**` 等所有内部模块路径
- 每个 `*InternalController` 必须自行校验内部 JWT 并从 `uid` claim 提取用户 ID；禁止使用 `X-User-Id`

**注意**：`JwtFilter` 和 `SecurityConfig` 中写 JSON 响应均须注入 Spring 管理的 `ObjectMapper` Bean（由 `JacksonConfig` 声明，已注册 `JavaTimeModule`），**禁止** `new ObjectMapper()`，否则无法序列化 `ApiResponse.timestamp`（`java.time.Instant` 类型）。

## SecurityConfig 授权规则

```
/api/v1/auth/**                    → permitAll()
/api/v1/quota/**                   → permitAll()
/api/v1/mcp/internal/**            → permitAll()   # 内部 JWT 在 Controller 校验
/api/v1/mcp/**                     → authenticated()
/api/v1/skills/internal/**         → permitAll()
/api/v1/skills/**                  → authenticated()
/api/v1/apiconfig/internal/**      → permitAll()
/api/v1/apiconfig/**               → authenticated()
/api/v1/memory/internal/**         → permitAll()
/api/v1/memory/**                  → authenticated()
/api/v1/websearch/internal/**      → permitAll()
/api/v1/websearch/**               → authenticated()
/api/v1/subscriptions/internal/**  → permitAll()
/api/v1/subscriptions/**           → authenticated()
/api/v1/notification/**            → authenticated()
/api/v1/marketplace/admin/**       → hasRole("ADMIN")
/api/v1/marketplace/internal/**    → permitAll()   # 内部 JWT 在 Controller 校验
/api/v1/marketplace/install        → authenticated()
/api/v1/marketplace/uninstall      → authenticated()
/api/v1/marketplace/rate           → authenticated()
/api/v1/marketplace/**             → permitAll()
anyRequest                         → authenticated()   # 新端点必须显式声明授权策略
```

- `authenticationEntryPoint` 统一返回 `ApiResponse.error("Authentication required")`（JSON，HTTP 401），不返回 HTML 重定向

## 前端对接约定

- Java 返回 401 时，Flutter 的 `AuthInterceptor` 自动用 refresh token 续签，续签成功后重试原请求
- 续签失败则清除所有本地 token，用户状态变为未登录

---

## 内部 JWT 与跨服务认证

### 内部端点鉴权契约

所有 `*InternalController` 必须使用 `tokenService.validateAndExtractUserId(String authHeader)` 从内部 JWT 的 `uid` Claim 中提取 `Long` 型 userId，并在 Claim 缺失或签名无效时返回 401。**禁止**读取 `@RequestHeader("X-User-Id")` 作为身份标识——该 Header 可被服务内部任意伪造（OWASP A01）。

实现模式：
1. 调用 `validateAndExtractUserId(authHeader)` 获得 userId
2. 若返回 `null` 则直接 `return ApiResponse.unauthorized()`
3. 以该 userId 进行业务逻辑

所有 `*InternalController.validateInternalToken(String authHeader)` 的旧接口已废弃，禁止新增调用。注意 `authHeader == null || authHeader.isBlank()` 仍须在 `startsWith("Bearer ")` 前判断以防 NPE。

### Java → Python 内部调用

所有 Java 服务主动调用 Python 的场景（包括 `SubscriptionExecutor`）必须使用 `tokenService.generateInternalTokenForUser(String.valueOf(userId))` 生成带 `uid` Claim 的用户级 JWT，**禁止**使用 `generateInternalServiceToken()`（不含 `uid` Claim，Python 侧 `get_internal_token_uid` 会返回 null 导致 401）。Python 端点通过 `get_internal_token_uid` FastAPI 依赖从 JWT 提取用户 ID。

### JWT 时钟容差

`TokenService` 在 access token / internal token 校验时统一应用 `CLOCK_SKEW_LEEWAY = 30s`：
- `isAccessTokenValid()` 在显式过期检查中使用 `Instant.now().minus(CLOCK_SKEW_LEEWAY)` 作为过期截止点
- `isInternalTokenValid()` / `parseClaims()` / `extractInternalUserId()` 通过 `Jwts.parser().clockSkewSeconds(CLOCK_SKEW_LEEWAY.toSeconds())` 在解析层应用同等容差

30s 与 RFC 7519 §4.1.4 "小幅 leeway" 推荐一致：足以吸收 NTP 抖动和移动设备时钟偏差，但不足以让攻击者重用刚被吊销的 Token。

### JWT 密钥长度校验

`TokenService` 构造器在生成 `SecretKey` 前校验 `jwtSecret` 和 `internalSecret` 的 UTF-8 字节长度 ≥ 32（256 bits for HMAC-SHA256），不满足时抛出 `IllegalArgumentException` 使应用启动失败。避免运行时因弱密钥导致难以诊断的签名/验证错误。

### API Key 加密密钥校验

`ApiKeyEncryptionConfig.aesBytesEncryptor` Bean 在 Base64 解码 `API_KEY_ENCRYPTION_SECRET` 时捕获 `IllegalArgumentException`，提供明确的错误信息指出密钥不是有效 Base64 格式，区别于解码后长度不等于 32 字节的错误。

### MemoryService value 大小限制

`MemoryService.put()` 写入前校验 `req.value().toString().length() > MAX_VALUE_SERIALIZED_BYTES`（`MAX_VALUE_SERIALIZED_BYTES=10_000`），超限时抛出 `BadRequestException`。防止恶意或错误的客户端写入超大 blob 撑满 `user_memories` 表行 / embedding 列。Python 侧 `save_memory` 工具同样有 2000 字符的内容安全校验；Java 侧 10_000 字符兜底为最后防线。


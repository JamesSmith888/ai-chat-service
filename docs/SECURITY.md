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
- `/api/v1/mcp/internal/**`
- `/api/v1/skills/internal/**`
- `/api/v1/apiconfig/internal/**`
- `/api/v1/memory/internal/**`
- `/api/v1/websearch/internal/**`
- `/api/v1/subscriptions/internal/**`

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
/api/v1/marketplace/install        → authenticated()
/api/v1/marketplace/uninstall      → authenticated()
/api/v1/marketplace/rate           → authenticated()
/api/v1/marketplace/**             → permitAll()
anyRequest                         → permitAll()   # 其余暂时开放
```

- `authenticationEntryPoint` 统一返回 `ApiResponse.error("Authentication required")`（JSON，HTTP 401），不返回 HTML 重定向

## 前端对接约定

- Java 返回 401 时，Flutter 的 `AuthInterceptor` 自动用 refresh token 续签，续签成功后重试原请求
- 续签失败则清除所有本地 token，用户状态变为未登录

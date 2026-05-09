# AGENTS.md

本文件是 AI 编码 Agent 处理 `org.jim.aichatservice` 包下所有代码时的补充规范。
根目录 `ai-chat-service/AGENTS.md` 为主文档，本文件补充 Controller 层的统一代码格式要求。

---

## Controller 代码规范

### 类注解顺序（固定，不可调换）

```java
@Slf4j
@RestController
@RequestMapping("/api/v1/<domain>")
@RequiredArgsConstructor
public class XxxController {
    ...
}
```

### 依赖注入

- 只允许构造器注入，通过 Lombok `@RequiredArgsConstructor` 自动生成
- 禁止使用 `@Autowired` 字段注入

### HTTP 方法选择

| 场景 | 方法 |
|---|---|
| 默认：所有写操作、查询操作 | `@PostMapping` |
| 幂等读取（如获取当前用户信息） | `@GetMapping` |
| 其他（PUT / PATCH / DELETE） | **禁止使用** |

### 请求与响应

- 每个接口必须有独立的 `XxxRequest` 类（record 优先）
- 每个接口必须返回 `ResponseEntity<ApiResponse<XxxResponse>>`
- Request 和 Response DTO 统一放在该域包的 `dto/` 子包中
- 禁止在方法签名中使用 `@RequestParam` 传递业务参数，改用 Request 对象
- **例外**：当参数来源是 HTTP Header（如 `Authorization`）时，允许使用 `@RequestHeader`；此时不需要封装 Request 对象，直接在方法签名中读取 header 值

  ```java
  @PostMapping("/validate")
  public ResponseEntity<ApiResponse<ValidateResponse>> validate(
          @RequestHeader("Authorization") String authorizationHeader) {
      ...
  }
  ```

### 方法体规范

```java
@PostMapping("/action")
public ResponseEntity<ApiResponse<XxxResponse>> action(
        @RequestBody @Valid XxxRequest request) {
    XxxResponse response = xxxService.action(request);
    return ResponseEntity.ok(ApiResponse.ok(response));
}
```

方法体内只允许出现：
1. 一次 Service 调用
2. 一次结果包装
3. 一次 return

**禁止**在 Controller 方法内出现 `if`、`for`、数据转换、异常捕获等业务逻辑，全部下沉到 Service 层。

### 响应状态码

| 场景 | 状态码 |
|---|---|
| 操作成功 | 200 |
| 资源创建成功 | 201 |
| 客户端错误 | 4xx（由 `GlobalExceptionHandler` 统一处理） |
| 服务端错误 | 5xx（由 `GlobalExceptionHandler` 统一处理） |

### DTO 规范

```java
// 请求 DTO - 放在 dto/ 子包，使用 record
public record CreateXxxRequest(
        @NotBlank String name,
        @NotNull Long relatedId
) {}

// 响应 DTO - 放在 dto/ 子包，使用 record
public record XxxResponse(
        Long id,
        String name
) {}
```

- 优先使用 Java `record` 定义不可变 DTO
- 请求字段使用 Bean Validation 注解（`@NotBlank`、`@NotNull`、`@Size`、`@Email` 等）
- 禁止将 JPA 实体类直接作为响应体返回
- 禁止在响应 DTO 中包含敏感字段（密码、内部 token 等）

---

## 内部服务 Controller 规范

供其他后端服务（如 ai-chat-agent）调用的"内部接口"遵循以下额外规范：

- 路径前缀统一为 `/api/v1/<domain>/internal/`，与用户端接口路径隔离
- 鉴权：通过 `@RequestHeader("Authorization")` 读取内部 JWT，调用 `TokenService.isInternalTokenValid()` 验证，并通过 `TokenService.extractInternalUserId()` 从 `uid` Claim 读取目标用户 ID；禁止读取 `X-User-Id`
- **不使用** `@AuthenticationPrincipal`，内部接口不走 Spring Security 用户上下文
- 内部接口**不对外暴露**，由 `SecurityConfig` 中 `.requestMatchers("/api/v1/*/internal/**").permitAll()` 放行（跳过 JwtFilter），由自身验证内部 token
- 内部接口的校验逻辑下沉到 Controller 的私有方法或单独的 `validateInternalToken()` 方法，不污染 Service 层

```java
@PostMapping("/internal/xxx/list")
public ResponseEntity<ApiResponse<XxxInternalListResponse>> internalList(
        @RequestHeader("Authorization") String authorizationHeader) {
    Long userId = validateAndExtractUserId(authorizationHeader);
    XxxInternalListResponse response = xxxService.listByUserId(userId);
    return ResponseEntity.ok(ApiResponse.ok(response));
}

private Long validateAndExtractUserId(String authorizationHeader) {
    String token = authorizationHeader.startsWith("Bearer ")
            ? authorizationHeader.substring(7)
            : authorizationHeader;
    if (!tokenService.isInternalTokenValid(token)) {
        throw new UnauthorizedException("Invalid internal service token");
    }
    Long userId = tokenService.extractInternalUserId(token);
    if (userId == null) {
        throw new UnauthorizedException("Internal token missing required uid claim");
    }
    return userId;
}
```

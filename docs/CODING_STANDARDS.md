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

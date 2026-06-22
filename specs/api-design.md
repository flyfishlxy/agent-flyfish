# API 设计约定

## RESTful 规范

所有接口必须遵循 RESTful 风格，核心原则：

### HTTP 方法语义

| 方法 | 语义 | 幂等 | 示例 |
|------|------|------|------|
| `GET` | 查询资源 | 是 | `GET /orders/{id}` 查询订单 |
| `POST` | 创建资源 / 复杂查询 | 否 | `POST /orders` 创建订单；`POST /orders/page` 分页查询 |
| `PUT` | 全量更新资源 | 是 | `PUT /products/{id}` 更新产品 |
| `DELETE` | 删除资源 | 是 | `DELETE /items/{id}` 删除条目 |

### URL 设计规范

- **资源用名词复数**：`/orders`、`/products`、`/items`，**禁止动词**（`/getOrder`、`/deleteProduct` ❌）
- **层级关系用路径表达**：`/users/{userId}/orders`（某用户的订单）
- **操作型接口用动词**：仅限无法用名词表达的场景，如 `/export`、`/import`、`/sync`
- URL 全小写，短横线分隔（如 `/user-auth`、`/order-detail`）
- 类注解：`@RestController` + `@RequestMapping("/模块名")`

### 查询与写入

- 简单查询用 `GET` + `@RequestParam`：`GET /orders?status=PENDING&page=1`
- 分页/复杂条件查询因参数较多，允许用 `POST` + `@RequestBody`：`POST /orders/page`
- 写入操作用 `POST/PUT/DELETE`，参数用 `@RequestBody` 接收 JSON

### 状态码

- 业务层不直接操作 HTTP 状态码，统一返回 `200` + `Result<T>` 结构
- 业务成功/失败通过 `Result.success` / `Result.fail` 区分（详见下方统一响应章节）

## 统一响应

必须使用统一响应类 `Result<T>`（位于 `infrastructure` 模块），**不要自定义响应类**：

```java
Result.success(data)                        // 成功，带数据
Result.success()                             // 成功，无数据
Result.fail("错误信息")                      // 失败，带消息（code 默认 "500"）
Result.fail("错误码", "错误信息")            // 失败，带业务错误码
```

**注意**：项目中没有 `Results` 工具类，统一用 `Result` 的静态方法。

### 异常码体系

异常码通过枚举定义，分为两层：

1. **`AgentFlyfishExceptionCode`**（业务异常码）：简单 `(code, message)` 格式
   - `INVALID_ARGS("1", "参数无效")`
   - `COMMON_BIZ_EXP("2", "业务异常")`
   - `USER_UNAUTHORIZED("401", "无权限操作")`
   - `EXTERNAL_BIZ_EXP("500", "外部系统接口调用异常")`

2. **`ErrorCode`**（系统错误码）：`(code, codeSign, message)` 格式，最终 code 为 `codeSign + "_" + code`
   - `DB_ERROR("1", "SYS", "数据库异常")` → 实际 code 为 `SYS_1`
   - `CACHE_ERROR("2", "SYS", "缓存异常")` → 实际 code 为 `SYS_2`

业务异常抛 `ServiceException`，系统级异常直接抛 `RuntimeException` 或其子类。

## 参数校验

项目中使用以下方式，优先级：

1. **`@Valid`**（JSR-303）：用于 `@RequestBody` 参数校验（推荐）
2. **`@Validated`**：用于类级别校验
3. **`AssertUtils`**（项目自定义工具类）：业务参数断言，抛 `ServiceException`

## 全局异常处理

已有 `GlobalExceptionHandler`（`@RestControllerAdvice`），自动处理：

- `ServiceException` → 业务异常，返回 `Result.fail(code, message)`
- `MethodArgumentNotValidException` → 参数校验异常，返回 400
- `ConstraintViolationException` → 约束违反异常，返回 400
- `IllegalArgumentException` → 参数异常，返回 400
- 其他 `Exception` → 通用异常，返回 500

**不要在 Controller 中 try-catch 再返回错误响应**，直接抛 `ServiceException` 让全局处理器处理。

## 依赖注入

- 推荐构造器注入
- 较老代码：`@Resource` 字段注入

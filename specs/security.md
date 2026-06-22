# 安全规约

## 1. 敏感信息管理

### 1.1 禁止明文硬编码

**所有敏感信息必须通过环境变量注入，禁止在代码或配置文件中硬编码，禁止在配置文件中提供明文默认值。**

```properties
# ❌ 错误：明文硬编码
agentflyfish.apk-key=sk-your-actual-key-here
spring.datasource.password=root123

# ❌ 错误：环境变量 + 明文默认值
spring.datasource.password=${MYSQL_PASSWORD:root123}
agentflyfish.apk-key=${DASHSCOPE_API_KEY:sk-your-actual-key-here}

# ✅ 正确：纯环境变量，无默认值
spring.datasource.password=${MYSQL_PASSWORD}
agentflyfish.apk-key=${DASHSCOPE_API_KEY}
```

### 1.2 必须使用环境变量的配置项

| 配置项 | 环境变量名 | 说明 |
|--------|-----------|------|
| DashScope API Key | `DASHSCOPE_API_KEY` | 大模型调用密钥 |
| 数据库密码 | `MYSQL_PASSWORD` | MySQL 连接密码 |
| MCP 服务鉴权 | `MCP_DCARE_AUTH` | MCP 服务 Authorization 头 |
| Kano App Key | `KANO_APP_KEY` | 文件存储 App Key |
| Kano Sign Key | `KANO_SIGN_KEY` | 文件存储签名密钥 |
| OAuth ClientSecret | `OAUTH_CLIENT_SECRET` | OAuth 认证密钥 |

### 1.3 测试配置

- 测试配置（如 `application-e2e.yml`）同样禁止硬编码真实凭据
- 测试所需的密钥应通过 CI/CD 环境变量或本地 `.env` 文件注入
- `.env` 文件必须加入 `.gitignore`

### 1.4 密钥泄露应急

如果密钥已提交到 Git 仓库：
1. **立即轮换密钥**（仅从 Git 历史中删除不够，因历史仍可访问）
2. 使用环境变量替换硬编码值
3. 考虑使用 `git filter-branch` 或 BFG 清理 Git 历史

---

## 2. SQL 注入防护

- MyBatis XML 中**必须使用 `#{}`** 参数化查询
- **禁止使用 `${}`** 拼接用户输入
- `${}` 仅允许用于 MyBatis 动态列名/表名（非用户输入），需加注释说明原因

```xml
<!-- ❌ 错误：SQL 注入风险 -->
<select id="selectByColumn">
    SELECT * FROM ${tableName} WHERE ${columnName} = '${value}'
</select>

<!-- ✅ 正确：参数化查询 -->
<select id="selectById">
    SELECT * FROM task WHERE id = #{id} AND gmt_deleted IS NULL
</select>
```

---

## 3. XSS 防护

- 前端**禁止**使用 `dangerouslySetInnerHTML` 渲染用户输入
- React 默认对 JSX 表达式进行 HTML 转义，通常无需额外处理
- 如确需渲染 HTML，必须使用 DOMPurify 等库进行消毒

---

## 4. 权限校验

- Controller 接口应考虑是否需要鉴权
- 当前开发阶段硬编码的 userId（`"user_00001"`、`1L`）**上线前必须替换**为 OAuth 上下文获取
- 后端通过 OAuth 上下文获取：`SecurityContextHolder.getContext().getAuthentication()`
- 前端通过 AuthProvider 获取：`const { user } = useAuth()`

---

## 5. 其他安全要求

- HTTP 响应不暴露内部异常堆栈（已由 `GlobalExceptionHandler` 处理）
- 文件上传接口需校验文件类型和大小
- SSE 连接需考虑认证和超时处理

# 前端开发规约

## 1. 项目配置

### 1.1 Vite 配置

- `vite.config.ts` 的 `base` 必须为 `/agent-flyfish/`
- API 代理目标：`http://127.0.0.1:9966`（后端端口）

### 1.2 路由配置

- BrowserRouter 必须设置 `basename="/agent-flyfish"`

  ```tsx
  // ✅ 正确
  <BrowserRouter basename="/agent-flyfish">

  // ❌ 错误
  <BrowserRouter>
  ```

### 1.3 API 基础路径

| 环境 | 配置值 | 文件 |
|------|--------|------|
| 开发 | `VITE_API_BASE_URL=http://127.0.0.1:9966/agent-flyfish` | `.env.development` |
| 测试 | `VITE_API_BASE_URL=/agent-flyfish` | `.env.test` |
| 生产 | `VITE_API_BASE_URL=/agent-flyfish` | `.env.production` |
| 默认回退 | `"/agent-flyfish"` | `api/base-url.ts` |

**注意**：测试/生产环境必须使用相对路径 `/agent-flyfish`，不要带域名。

---

## 2. 构建与部署

### 2.1 构建命令

```bash
# 开发环境
npm run dev

# 生产构建
npm run build

# 测试环境构建（必须指定 --mode test）
npm run build -- --mode test
# 或使用快捷脚本（建议添加到 package.json）
npm run build:test
```

### 2.2 构建产物

- 构建产物自动输出到 `../backend/web/src/main/resources/static/`
- 不要手动修改 `static/` 目录下的文件
- 前端构建由 Maven `exec-maven-plugin` 在 `generate-resources` 阶段自动执行

### 2.3 OAuth 认证

- 本地开发时可在 `frontend/.env.development` 中添加 `VITE_OAUTH_ENABLED=false` 跳过认证
- 生产环境必须启用 OAuth

---

## 3. 代码规范

### 3.1 crypto.randomUUID 兼容

HTTP 环境下 `crypto.randomUUID` 不可用，必须有 fallback：

```typescript
// ✅ 正确：可选链 + 空值合并
const id = crypto.randomUUID?.() ?? generateFallbackId();

// ❌ 错误：无 fallback
const id = crypto.randomUUID();
```

### 3.2 用户身份获取

**禁止硬编码 userId**，必须从认证上下文获取：

```typescript
// ❌ 错误
const CURRENT_USER_ID = "user_00001";

// ✅ 正确：从 AuthProvider 获取
const { user } = useAuth();
const userId = user.id;
```

### 3.3 API 路径统一

- 统一使用 `/api/v1/` 前缀（与后端 Controller `@RequestMapping` 保持一致）
- 所有 API 路径必须有前导斜杠
- API 请求统一通过 `api/request.ts` 的 Axios 实例发送

```typescript
// ✅ 正确
request.get("/api/v1/tasks/stats")

// ❌ 错误：缺少前导斜杠
request.get("api/v1/tasks/stats")

// ❌ 错误：缺少 /api/v1 前缀
request.get("/tasks/stats")
```

---

## 4. 目录结构

```
frontend/src/
├── api/                    — API 请求层，按业务模块划分
│   ├── request.ts          — Axios 封装（拦截器 + 统一错误处理）
│   ├── sse.ts              — SSE 流式请求封装
│   ├── base-url.ts         — API Base URL 管理
│   └── modules/            — 按业务模块划分的 API 函数
├── components/
│   ├── agentchat/          — AI 对话通用组件
│   ├── layouts/            — 布局组件
│   └── ui/                 — shadcn/ui 基础组件
├── lib/
│   ├── agui/               — AG-UI 协议客户端 & 类型定义
│   └── oauth/              — OAuth 认证
├── pages/                  — 页面组件
├── store/                  — Zustand 状态管理
└── hooks/                  — 自定义 Hook（文件名 use-xxx.ts）
```

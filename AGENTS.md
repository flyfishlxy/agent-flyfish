# AGENTS.md

本文件为 AI 编程助手提供代码库指导。只包含 AI 不借助它就容易犯错的内容。

## 项目目录结构

```
agent-flyfish/
├── backend/          # 后端 Maven 多模块项目
│   ├── pom.xml       # 父 POM
│   ├── agent/
│   ├── biz/
│   ├── infrastructure/
│   ├── tool/
│   └── web/
├── frontend/         # 前端 Vite + React 项目
├── docs/             # 文档
├── prd/              # 产品需求文档
├── skills/           # 技能模块
└── specs/            # 规范文档
```

## 构建与运行

项目采用前后端分离开发模式，后端和前端需分别启动。

### 后端

- 启动后端：`cd backend && mvn spring-boot:run -pl web`（必须指定 `-pl web`，只有 web 模块可启动）
- 打包：`cd backend && mvn clean package -DskipTests`
- 运行 JAR：`java -jar backend/web/target/agent-flyfish.jar`
- 仅构建 web 模块：`cd backend && mvn clean package -DskipTests -pl web`
- 跳过前端构建：`cd backend && mvn compile -DskipFrontend`（适用于只改后端、加速编译的场景）

### 前端

- 安装依赖：`cd frontend && npm install`
- 启动开发服务器：`cd frontend && npm run dev`（默认端口 5173，API 代理到后端 9977）
- 手动构建：`cd frontend && npm run build`（产物自动输出到 `../backend/web/src/main/resources/static/`）
- 前端访问地址：`http://localhost:5173/agent-flyfish/`

## 项目架构

Maven 多模块项目，模块间依赖方向**严格单向**：

```
infrastructure（底层：MCP/工具类/异常/领域模型）
    ↑
tool（AI 工具定义：HITL / 时间）←── biz（数据访问：原生 MyBatis/MySQL）
    ↑                                                   ↑
    └────── agent（智能体核心：ReAct Agent + AgentScope Java）
                    ↑
                  web（Spring Boot 启动入口 + REST Controller）
```

- `infrastructure`：所有模块的基础，定义 domain（`Result`）、exception（`ServiceException`/`ErrorCode`）、mcp、util（Jackson/JSON/Prompt）
- `tool`：AI 工具定义（HITL 人机交互、时间查询），仅依赖 infrastructure
- `biz`：数据访问层（MyBatis Mapper + PO + XML），目前仅包含 common（SkillCallStats），后续按需添加业务子模块
- `agent`：智能体核心，依赖 infrastructure + tool + biz；包含 ReAct Agent 配置、Prompt 模板、Hook/服务/模型
- `web`：启动入口 + Controller

**注意**：web 模块的 pom.xml 中 biz 依赖被注释掉了，biz 的传递依赖通过 agent 间接引入。

## 技术栈防错要点

- **ORM 是原生 MyBatis**，不是 MyBatis-Plus。禁止使用 `@TableName`、`@TableId`、`@TableField`、`@EnumSimpleValue`、`BaseMapper<DO>` 等 MyBatis-Plus 特有注解和类
- 数据库：MySQL，不是 PostgreSQL/SQLite
- **JSON 库统一使用 Jackson**，不要引入 Fastjson/Gson。Jackson 工具类：`JackSonUtils`，通用 JSON 工具：`JsonUtils`
- **集合工具统一使用 Spring CollectionUtils**（`org.springframework.util.CollectionUtils`），不要引入 commons-collections4
- 主键策略：业务 ID 用 ULID（`UlidCreator.getMonotonicUlid()`），物理主键用 Long 自增

## 智能体目录结构

项目采用**主-子智能体协作**模式，每个智能体在 `agent` 模块下有独立包目录和 Prompt 模板：

| 智能体 | 包目录 | 类型 | 说明 |
|--------|--------|------|------|
| **mainAgent** | `/mainagent/` | 主智能体 | 统一入口，负责意图识别、任务分发、子智能体调度 |

**必须遵循目录归属原则**：
- 每个智能体的代码（Config、Service 等）**必须放在对应的包目录下**，主智能体的代码必须在 `mainagent/` 下
- 新增子智能体时：1) 在 `agent/{agentName}/` 创建 AgentConfig 2) 在 `prompt/{agentName}/` 添加提示词 3) 子智能体实现 `SubAgentProvider` + `SubAgentToMainAgentToolkitRegistrar`

## 提示词管理

- 提示词文件位于 `backend/agent/src/main/resources/prompt/{agentName}/system.md`，按智能体名称命名目录
- 使用 `PromptReader` 工具类读取模板

## 配置

- 后端端口：**9977**（不是默认 8080）
- 前端开发端口：**5173**（Vite dev server，代理 API 到后端 9977）
- Context Path：`/agent-flyfish`
- 默认 Profile：`dev`
- 本地覆盖配置：创建 `application-local.properties`（已被 `.gitignore` 排除）
- 必需外部依赖：DashScope API Key、MySQL、Node.js 20+（前端构建）
- 本地登录认证：前端采用本地登录模式，用户信息存储在 localStorage

## 前端开发规范

- 前端代码**必须放在**工程根目录 `frontend/` 下
- `frontend/src/` 主要目录说明：
  - `api/` — API 请求层
  - `api/request.ts` — Axios 封装，`api/sse.ts` — SSE 流式请求封装
  - `components/agentchat/` — AI 对话通用组件（消息列表 / 输入栏 / 步骤展示 / 代码块 / 推理详情面板）
  - `components/layouts/` — 布局组件（`app-shell.tsx` → 导出 `AppShell`）
  - `components/ui/` — shadcn/ui 基础组件
  - `lib/agui/` — AG-UI 协议客户端 & 类型定义
  - `lib/oauth/` — 本地登录认证（AuthProvider / AuthGuard / user-store）
  - `pages/` — 页面组件（agentchat-page / not-found-page）
- 项目打包后前端构建产物**必须自动输出到** `backend/web/src/main/resources/static/` 目录
- SPA 路由支持：`SpaWebConfig` 拦截非 API 的 404 请求，回退到 `index.html`

## 注意事项

- `web` 模块打包 finalName 为 `agent-flyfish`，不是默认 artifactId
- 项目当前零测试文件，修改后请手动验证接口
- Swagger UI：`http://localhost:9977/agent-flyfish/swagger-ui.html`

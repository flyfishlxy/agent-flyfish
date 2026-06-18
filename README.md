# FlyfishX

基于 [AgentScope Java](https://github.com/modelscope/agentscope-java) 的智能体应用平台，ReAct Agent + 主-子智能体协作架构。

## 特性

- **ReAct 智能体**：基于 AgentScope Java 的 ReAct Agent，支持 Plan 模式 + Hook 链
- **主-子智能体协作**：主智能体统一调度，子智能体按需挂载，新增子智能体无需修改主智能体
- **AG-UI 协议**：支持 [AG-UI](https://docs.ag-ui.com/) 协议的 SSE 实时流式事件推送
- **MCP 工具集成**：通过 MCP（Model Context Protocol）协议集成远程工具服务
- **HITL 人机交互**：Human-In-The-Loop 支持（追问 / 确认 / 澄清），前端 5 种表单控件
- **安全护栏**：独立 LLM 上下文做内容安全分类，输入输出双重检查，防越狱污染
- **长期记忆**：持久化长期记忆 + 智能上下文管理（AutoContext），支持开关控制
- **会话持久化**：基于 MySQL 的会话存储
- **可观测性**：OpenTelemetry Tracing + MySQL Span 持久化 + AgentScope Studio

## 技术栈

| 分类 | 技术 | 说明 |
|------|------|------|
| **核心框架** | Spring Boot 3.4 | Web 应用框架 |
| **AI 框架** | Spring AI 1.1 + Spring AI Alibaba | Spring AI 抽象层 + DashScope 扩展 |
| **Agent 框架** | AgentScope Java 1.0 | Agent 运行时（Core + AG-UI + Session MySQL） |
| **大模型** | DashScope（通义千问） | 阿里百炼云端模型服务 |
| **ORM** | MyBatis 3.0 | 原生 MyBatis（非 MyBatis-Plus） |
| **数据库** | MySQL 8.0+ | 业务数据 + 会话 + Span 持久化 |
| **前端** | React 19 + Vite 8 + Tailwind CSS 4 | SPA 单页应用 |

## 项目结构

```
agent-flyfish/
├── backend/                    # 后端 Maven 多模块
│   ├── infrastructure/         #   基础设施：域模型 / 异常 / MCP / 工具类
│   ├── tool/                   #   AI 工具：HITL / 子Agent进度 / 时间
│   ├── biz/                    #   数据访问：MyBatis Mapper / PO / Service
│   ├── agent/                  #   智能体核心：ReAct Agent / Prompt / Hook / 技能
│   └── web/                    #   启动入口 + Controller
├── frontend/                   # 前端 React 19 + Vite 8
├── docs/                       # 文档
├── specs/                      # 开发规范
└── skills/                     # 技能模块
```

模块依赖方向**严格单向**：

```
infrastructure ← tool ← agent ← web
                  ↑        ↑
                  └── biz ─┘
```

## 快速开始

### 环境要求

- Java 17+
- Maven 3.6+
- Node.js 20+
- MySQL 8.0+
- DashScope API Key

### 配置

1. 创建 `backend/web/src/main/resources/application-local.properties`（已被 `.gitignore` 排除）
2. 设置环境变量：

```bash
export DASHSCOPE_API_KEY=your_api_key
export MYSQL_PASSWORD=your_password
```

3. 初始化数据库：执行 `docs/schema.sql`

### 启动

后端和前端分别启动：

```bash
# 1. 启动后端
cd backend
mvn spring-boot:run -pl web

# 2. 启动前端
cd frontend
npm install
npm run dev
```

- 后端：`http://localhost:9977/agent-flyfish`
- 前端：`http://localhost:5173/agent-flyfish/`
- Swagger UI：`http://localhost:9977/agent-flyfish/swagger-ui.html`

### 构建

```bash
# 前后端一起构建（Maven 自动构建前端）
cd backend && mvn clean package -DskipTests

# 仅后端
cd backend && mvn compile -DskipFrontend

# 仅前端
cd frontend && npm run build
```

## 扩展指南

### 添加子智能体

1. 在 `backend/agent/src/main/java/.../agent/{name}/` 创建 AgentConfig
2. 在 `backend/agent/src/main/resources/prompt/{name}/` 添加 system.md
3. 实现 `SubAgentProvider` + `SubAgentToMainAgentToolkitRegistrar`
4. 无需修改 MainAgentConfig — 主智能体自动发现新子 Agent

### 添加工具

1. 在 `tool` 模块下创建工具类，使用 AgentScope `@Tool` / `@ToolParam` 注解
2. 在 Agent 配置的 Toolkit 中注册

### 添加 MCP 服务

在 `application.properties` 中配置：

```properties
# MCP Server 注册
agentflyfish.mcp.servers.{name}.target=https://your-mcp-server.com/mcp
agentflyfish.mcp.servers.{name}.headers.Authorization=your_token

# Agent 授权
agentflyfish.mcp.agent-servers.mainAgent[0]={name}
```

### 安全护栏配置

安全护栏通过独立 LLM 实例做内容安全分类。可配置业务上下文：

```properties
# 应用业务上下文描述（注入安全分类提示词）
agentflyfish.safety.app-context=个人助手应用
# 拒绝回复文案
agentflyfish.safety.refusal-text=根据安全合规要求，我无法处理此问题。
```

## 关键配置项

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `server.port` | 9977 | 后端端口 |
| `server.servlet.context-path` | /agent-flyfish | 上下文路径 |
| `agentflyfish.mcp.enabled` | true | MCP 工具集成开关 |
| `agentflyfish.session.mysql.enabled` | false | MySQL 会话持久化 |
| `agentflyfish.observability.mysql-exporter.enabled` | false | MySQL Span 导出 |
| `agentflyfish.agentscope.studio.enabled` | false | AgentScope Studio 可观测性 |

## 注意事项

- ORM 是**原生 MyBatis**，禁止使用 MyBatis-Plus 特有注解
- 主键策略：业务 ID 用 ULID，物理主键用 Long 自增
- JSON 库统一使用 Jackson
- 集合工具统一使用 Spring CollectionUtils

## License

[Apache License 2.0](LICENSE)

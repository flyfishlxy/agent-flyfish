# 架构规约

## 1. 模块依赖方向

项目采用 Maven 多模块结构，模块间依赖方向**严格单向**：

```
infrastructure（底层：MCP/工具类/异常/领域模型）
    ↑
tool（AI 工具定义）←── biz（数据访问：原生 MyBatis/MySQL）
    ↑                        ↑
    └────── agent（智能体核心）──┘
                    ↑
                  web（Spring Boot 启动入口 + Controller）
```

### 1.1 允许的依赖

| 模块 | 可依赖 |
|------|--------|
| infrastructure | 无（最底层） |
| tool | infrastructure |
| biz | infrastructure |
| agent | infrastructure + tool + biz |
| web | agent（biz 通过 agent 传递依赖引入） |

### 1.2 禁止的依赖（反向依赖）

| 模块 | 禁止依赖 |
|------|---------|
| infrastructure | agent、biz、web、tool |
| tool | agent、biz、web |
| biz | agent、web |
| agent | web |

---

## 2. 分层访问规则

### 2.1 各层职责

| 层 | 包路径 | 职责 | 可直接访问 |
|---|--------|------|-----------|
| web（Controller） | `web/controller/` | 接收请求、参数校验、调用 Service/Facade 返回响应 | agent 层 Service/Facade、infrastructure 层工具类 |
| agent（智能体） | `agent/{智能体名}/` | Agent 配置、Prompt、技能定义、业务编排 | tool 层工具、biz 层 Mapper/Entity、infrastructure 层 |
| biz（数据访问） | `biz/dal/{业务域}/` | Mapper 接口、PO/Entity、XML SQL 映射 | infrastructure 层 |
| tool（AI 工具） | `tool/tools/` | HITL、子 Agent 进度、时间查询等 AI 工具 | infrastructure 层 |
| infrastructure | `infrastructure/` | 异常体系、领域模型、MCP、工具类 | 无 |

### 2.2 分层访问红线

- **web 层禁止直接 import biz 层的 Mapper/Repository/Entity**

  ```java
  // ❌ 错误：Controller 直接操作 biz 层 Mapper
  @RestController
  public class TaskController {
      private final TaskMapper taskMapper; // 禁止！
  }

  // ✅ 正确：Controller 通过 agent 层的 Service/Facade 访问
  @RestController
  public class TaskController {
      private final TaskService taskService;
  }
  ```

  当前 web 的 pom.xml 中 biz 依赖已被注释掉，biz 通过 agent 传递依赖引入。虽然编译可通过，但 Controller 直接 import biz 类违反了分层原则。后续应补齐 Service/Facade 封装。

- **biz 层禁止 import agent 层的任何类**
- **tool 层禁止 import agent/biz 层的任何类**

---

## 3. 目录归属规则

### 3.1 智能体代码目录

每个智能体的代码**必须放在对应的包目录下**，禁止跨目录放置：

| 智能体 | agent 模块包目录 | biz 模块包目录 | web 模块包目录 |
|--------|-----------------|---------------|---------------|
| mainAgent | `agent/mainagent/` | `biz/dal/mainagent/` | `web/controller/mainagent/` |
| 子智能体 | `agent/{agentName}/` | `biz/dal/{业务域}/` | `web/controller/{业务域}/` |

### 3.2 common 包使用规则

**只有多智能体共享的公共逻辑才可放在 `common/` 下**，否则必须归入对应智能体目录。

| 包路径 | 用途 | 归属判断 |
|--------|------|---------|
| `agent/common/config/` | AgentScope 全局配置 | ✅ 全局共享 |
| `agent/common/progress/` | 子智能体进度上报 | ✅ 多智能体共享 |
| `agent/common/longterm/` | 长期记忆 | ⚠️ 当前仅 mainAgent 使用，应移至 `mainagent/longterm/`，多智能体共享后再提取 |
| `agent/common/stats/` | Skill 调用统计 | ⚠️ 当前仅 mainAgent 使用，应移至 `mainagent/` |

### 3.3 不允许随意创建新的智能体目录

新增智能体时必须遵循以下步骤：
1. 在 `agent/{agentName}/` 创建 AgentConfig
2. 在 `prompt/{agentName}/` 添加提示词
3. 子智能体实现 `SubAgentProvider` + `SubAgentToMainAgentToolkitRegistrar`
4. 平台通过 `AguiAgentRegistryCustomizer` 注册独立 AG-UI 入口
5. 在 `biz/dal/{agentName}/` 和 `web/controller/{agentName}/` 创建对应目录

**辅助性智能体**（如 generatetitle）应归入 `mainagent/`，不单独建目录。
**测试用智能体**应放在 `test/` 模块，不放在 `agent/` 主代码中。

---

## 4. 跨模块引用注意事项

- MyBatis Mapper 接口方法可能仅在 XML 中引用，不算无效代码
- Spring Bean 可能通过名称字符串注入，不算无效代码
- AgentScope 的 Tool 类通过配置注册，即使无直接 Java 调用也不算无效代码
- 前端组件可能被动态路由加载，不算无效代码

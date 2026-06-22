# 命名规约

## 1. Java 后端

| 类型 | 规范 | 示例 | 反例 |
|------|------|------|------|
| 类名 | `UpperCamelCase`（大写字母开头） | `TaskController`、`UserServiceImpl` | `taskController`、`User_Service` |
| 方法名 | `lowerCamelCase`（小写字母开头） | `getById()`、`listDailyMemories()` | `GetById()`、`list_daily()` |
| 变量名 | `lowerCamelCase` | `userId`、`taskList` | `UserID`、`user_id` |
| 常量名 | `UPPER_SNAKE_CASE` | `MAX_RETRY_COUNT`、`DEFAULT_PAGE_SIZE` | `maxRetryCount`、`Max_Retry` |
| 包名 | 全小写，点分隔 | `com.flyfish.agent.biz.dal` | `com.flyfish.agent.Biz` |
| 枚举类 | `UpperCamelCase`，枚举值 `UPPER_SNAKE_CASE` | `ParentCodeEnum.ROOT` | `parentCodeEnum.root` |
| 接口名 | `UpperCamelCase`，不加 `I` 前缀 | `SysDictService`、`SysDictFacade` | `ISysDictService` |
| 实现类 | 接口名 + `Impl` | `SysDictServiceImpl` | `SysDictServiceImplementation` |

### 方法命名动词约定

| 操作 | 推荐动词 | 示例 |
|------|---------|------|
| 单条查询 | `get`/`find` | `getById()`、`findByStatus()` |
| 列表查询 | `list` | `listByOrgId()` |
| 分页查询 | `page` | `pageDailyMemories()` |
| 新增 | `save`/`insert` | `saveTask()`、`insertBatch()` |
| 修改 | `update` | `updateById()` |
| 删除 | `delete` | `deleteById()` |
| 统计 | `count`/`stat` | `countByDate()` |

---

## 2. MyBatis XML

| 类型 | 规范 | 示例 |
|------|------|------|
| SQL ID | `lowerCamelCase`，与 Mapper 方法名一致 | `selectById`、`insertBatch` |
| ResultMap ID | `lowerCamelCase`，格式 `xxxResultMap` | `longTermMemoryResultMap` |
| 参数名 | `lowerCamelCase`，与 `@Param` 一致 | `#{userId}`、`#{gmtDeleted}` |

---

## 3. 数据库

| 类型 | 规范 | 示例 |
|------|------|------|
| 表名 | `snake_case`，小写，模块前缀 | `platform_conversation`、`platform_message` |
| 列名 | `snake_case`，小写 | `gmt_created`、`user_id` |
| 逻辑删除字段 | `gmt_deleted`（时间戳，非布尔） | `gmt_deleted` ❌ `is_deleted` |

---

## 4. 前端 TypeScript/React

| 类型 | 规范 | 示例 | 反例 |
|------|------|------|------|
| 组件文件名 | `kebab-case.tsx` | `agent-chat-page.tsx` | `AgentChatPage.tsx` |
| 组件名 | `PascalCase` | `AgentChatPage` | `agentChatPage` |
| Hook 文件名 | `use-xxx.ts` | `use-agui-chat.ts` | `useAguiChat.ts` |
| Hook 名 | `use` 前缀 + `lowerCamelCase` | `useChatHistory` | `UseChatHistory` |
| 工具/常量文件名 | `kebab-case.ts` | `base-url.ts` | `baseUrl.ts` |
| 变量/函数名 | `lowerCamelCase` | `handleSubmit`、`currentPage` | `HandleSubmit`、`handle_submit` |
| 常量 | `UPPER_SNAKE_CASE` | `MAX_REDIRECT_COUNT` | `maxRedirectCount` |
| 类型/接口 | `PascalCase` | `ChatItem`、`AgentTurn` | `chatItem`、`IChatItem` |
| API 函数 | `lowerCamelCase`，动词开头 | `getTaskList()`、`createSession()` | `taskList()`、`GetTaskList()` |
| Store | `use` 前缀 + `lowerCamelCase` | `useChatStore` | `UseChatStore` |

**例外**：`App.tsx` 是 React 项目入口约定文件名，可豁免 kebab-case 规则。

---

## 5. API 路径

| 规范 | 说明 | 示例 |
|------|------|------|
| 风格统一 | 项目统一使用 `/api/v1/` 前缀 | `/api/v1/tasks`、`/api/v1/files` |
| 路径用名词复数 | — | `/tasks`、`/files` ❌ `/getTask` |
| 前导斜杠 | 所有 API 路径必须有前导斜杠 | `"/api/v1/tasks"` ❌ `"api/v1/tasks"` |

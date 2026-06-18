import { post, del } from "../request"

// ─── 类型定义 ─────────────────────────────────────────────────────────────────

export interface SessionItem {
  id: string
  userId: string
  threadId: string
  title: string | null
  workspaceId: string | null
  lastActiveTime: string
  gmtCreated: string
}

export interface SessionPageResult {
  pageNumber: number
  pageSize: number
  totalPages: number
  totalCount: number
  results: SessionItem[]
}

export interface SessionPageQuery extends Record<string, unknown> {
  pageNumber: number
  pageSize: number
  /** 可选：按工作空间过滤 */
  workspaceId?: string | number | null
}

// ─── 聊天消息详情类型（对应后端 AgentscopeChatMessageDetailVO） ────────────────

/** 后端 Msg 中单条 content 块 */
export interface MsgContentBlock {
  type: "text" | "thinking" | "tool_use" | "tool_result" | string
  // text 块
  text?: string
  // thinking 块
  thinking?: string
  // tool_use 块（ASSISTANT 调用工具时）
  id?: string                          // toolCallId，如 "call_1b94b0cbfa1b4bde92532e46"
  name?: string                        // 工具名，如 "ask_user"
  input?: Record<string, unknown>      // 工具入参（已解析的对象）
  content?: string                     // input 的 JSON 字符串形式（冗余字段）
  // tool_result 块（TOOL 角色消息中）
  output?: Array<{ type: string; text?: string }>  // 工具执行结果
  metadata?: Record<string, unknown> | null
}

/** 后端 Msg 结构（嵌套在 messages 字段中） */
export interface BackendMsg {
  id: string
  name: string | null
  role: "USER" | "ASSISTANT" | "TOOL" | "SYSTEM" | string
  content: MsgContentBlock[]
  metadata: Record<string, unknown>
  timestamp: string
}

/** 后端返回的单条聊天记录 */
export interface ChatMessageDetailItem {
  id: string
  userId: string
  threadId: string
  runId: string
  messages: BackendMsg
  agent: string | null
  messageTime: string
  messageIndex: number
  role: "USER" | "ASSISTANT" | string
}

export interface ChatDetailQuery extends Record<string, unknown> {
  threadId: string
}

// ─── API ──────────────────────────────────────────────────────────────────────

/**
 * 分页查询历史会话列表
 */
export async function fetchSessions(query: SessionPageQuery): Promise<SessionPageResult> {
  return post<SessionPageResult>("/api/ai/agui/sessions", query)
}

/**
 * 查询指定会话的聊天消息详情
 */
export async function fetchChatDetail(query: ChatDetailQuery): Promise<ChatMessageDetailItem[]> {
  return post<ChatMessageDetailItem[]>("/api/ai/agui/detail", query)
}

/**
 * 删除指定会话（逻辑删除）
 */
export async function deleteSession(threadId: string): Promise<boolean> {
  return del<boolean>(`/api/ai/agui/sessions/${threadId}`)
}

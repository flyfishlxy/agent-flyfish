/**
 * AG-UI 协议核心类型定义
 * 参考：https://docs.ag-ui.com/sdk/js/core/events
 */

// ─── 消息角色 ────────────────────────────────────────────────────────────────

export type MessageRole = "user" | "assistant" | "tool" | "system"

// ─── 对话消息（AG-UI 协议格式，用于请求体） ──────────────────────────────────

export interface AguiMessage {
  id: string
  role: MessageRole
  content: string | null
  toolCalls?: ToolCall[] | null
  toolCallId?: string | null
}

export interface ToolCall {
  id: string
  type: "function"
  function: {
    name: string
    arguments: string
  }
}

// ─── 请求体 ──────────────────────────────────────────────────────────────────

export interface RunAgentInput {
  threadId: string
  runId: string
  messages: AguiMessage[]
  context?: unknown[]
  state?: unknown | null
  forwardedProps?: unknown | null
}

// ─── 事件类型枚举 ─────────────────────────────────────────────────────────────

export const EventType = {
  RUN_STARTED: "RUN_STARTED",
  RUN_FINISHED: "RUN_FINISHED",
  RUN_ERROR: "RUN_ERROR",
  STEP_STARTED: "STEP_STARTED",
  STEP_FINISHED: "STEP_FINISHED",
  TEXT_MESSAGE_START: "TEXT_MESSAGE_START",
  TEXT_MESSAGE_CONTENT: "TEXT_MESSAGE_CONTENT",
  TEXT_MESSAGE_END: "TEXT_MESSAGE_END",
  TOOL_CALL_START: "TOOL_CALL_START",
  TOOL_CALL_ARGS: "TOOL_CALL_ARGS",
  TOOL_CALL_END: "TOOL_CALL_END",
  TOOL_CALL_RESULT: "TOOL_CALL_RESULT",
  STATE_SNAPSHOT: "STATE_SNAPSHOT",
  STATE_DELTA: "STATE_DELTA",
  MESSAGES_SNAPSHOT: "MESSAGES_SNAPSHOT",
  CUSTOM: "CUSTOM",
  RAW: "RAW",
  REASONING_MESSAGE_START: "REASONING_MESSAGE_START",
  REASONING_MESSAGE_CONTENT: "REASONING_MESSAGE_CONTENT",
  REASONING_MESSAGE_END: "REASONING_MESSAGE_END",
} as const

export type EventType = (typeof EventType)[keyof typeof EventType]

// ─── 事件结构 ─────────────────────────────────────────────────────────────────

export interface BaseEvent {
  type: EventType
  timestamp?: number
}

export interface RunStartedEvent extends BaseEvent {
  type: typeof EventType.RUN_STARTED
  threadId: string
  runId: string
}

export interface RunFinishedEvent extends BaseEvent {
  type: typeof EventType.RUN_FINISHED
  threadId: string
  runId: string
}

export interface RunErrorEvent extends BaseEvent {
  type: typeof EventType.RUN_ERROR
  message: string
  code?: string
}

export interface TextMessageStartEvent extends BaseEvent {
  type: typeof EventType.TEXT_MESSAGE_START
  messageId: string
  role: "assistant"
}

export interface TextMessageContentEvent extends BaseEvent {
  type: typeof EventType.TEXT_MESSAGE_CONTENT
  messageId: string
  delta: string
}

export interface TextMessageEndEvent extends BaseEvent {
  type: typeof EventType.TEXT_MESSAGE_END
  messageId: string
}

export interface ToolCallStartEvent extends BaseEvent {
  type: typeof EventType.TOOL_CALL_START
  toolCallId: string
  toolCallName: string
  parentMessageId?: string
}

export interface ToolCallArgsEvent extends BaseEvent {
  type: typeof EventType.TOOL_CALL_ARGS
  toolCallId: string
  delta: string
}

export interface ToolCallEndEvent extends BaseEvent {
  type: typeof EventType.TOOL_CALL_END
  toolCallId: string
}

export interface ToolCallResultEvent extends BaseEvent {
  type: typeof EventType.TOOL_CALL_RESULT
  messageId: string
  toolCallId: string
  content: string
  role?: "tool"
}

export interface ReasoningMessageStartEvent extends BaseEvent {
  type: typeof EventType.REASONING_MESSAGE_START
  messageId: string
  role: "reasoning"
}

export interface ReasoningMessageContentEvent extends BaseEvent {
  type: typeof EventType.REASONING_MESSAGE_CONTENT
  messageId: string
  delta: string
}

export interface ReasoningMessageEndEvent extends BaseEvent {
  type: typeof EventType.REASONING_MESSAGE_END
  messageId: string
}

export type AguiEvent =
  | RunStartedEvent
  | RunFinishedEvent
  | RunErrorEvent
  | TextMessageStartEvent
  | TextMessageContentEvent
  | TextMessageEndEvent
  | ToolCallStartEvent
  | ToolCallArgsEvent
  | ToolCallEndEvent
  | ToolCallResultEvent
  | ReasoningMessageStartEvent
  | ReasoningMessageContentEvent
  | ReasoningMessageEndEvent
  | BaseEvent

// ─── UI 层数据模型 ────────────────────────────────────────────────────────────

export type StepStatus = "streaming" | "done" | "error"

/**
 * 思考步骤
 */
export interface ReasoningStep {
  kind: "reasoning"
  id: string
  content: string
  status: StepStatus
}

/**
 * 工具调用步骤
 * 后续可根据 toolName 做特殊样式（如 ask_user）
 */
export interface ToolCallStep {
  kind: "toolcall"
  id: string
  toolName: string
  args: string       // 流式拼接的 JSON 参数字符串
  result?: string    // TOOL_CALL_RESULT 填入
  status: StepStatus
  /** 子智能体调用专属数据（toolName 以 agent_ 开头时填充） */
  subAgent?: SubAgentData
}

/** 子智能体调用的运行数据 */
export interface SubAgentData {
  /** 子智能体显示名称 */
  agentName: string
  /**
   * 进度阶段列表（按时间顺序）。
   * 每个阶段包含它触发的业务工具调用，方便 UI 按阶段分组展示。
   */
  stages: SubAgentStage[]
  /** 子智能体最终输出文本 */
  outputText?: string
}

export interface SubAgentStage {
  id: string
  stage: string
  /** 阶段状态：running=执行中，done=完成 */
  status: "running" | "done"
  /** 该阶段触发的业务工具调用（已过滤掉 report_subagent_progress） */
  toolCalls: SubAgentToolCall[]
  /** 该阶段的文本输出（kind=text 事件） */
  outputText?: string
}

export interface SubAgentToolCall {
  toolCallId: string
  toolName: string
  args: string
  result?: string
}

/**
 * 正文步骤
 */
export interface AssistantStep {
  kind: "assistant"
  id: string
  content: string
  status: StepStatus
}

export type TurnStep = ReasoningStep | ToolCallStep | AssistantStep

/**
 * 一次完整交互（RUN_STARTED → RUN_FINISHED）
 * 包含按顺序产生的所有步骤
 */
export interface AgentTurn {
  id: string          // runId
  steps: TurnStep[]
  status: StepStatus | "idle"
  timestamp: string
}

/**
 * 用户消息
 */
export interface UserMessage {
  kind: "user"
  id: string
  content: string
  timestamp: string
}

/**
 * 聊天列表项（用户消息 | 智能体回合）
 */
export type ChatItem = UserMessage | AgentTurn

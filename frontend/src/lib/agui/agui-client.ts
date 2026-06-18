import { ssePostJson } from "@/api"
import { buildApiUrl } from "@/api/base-url"
import { EventType, type AguiEvent, type RunAgentInput } from "../../lib/agui/types"

export interface SubAgentEventData {
  type: "tool_use" | "tool_result" | "text"
  toolName?: string
  toolCallId?: string
  args?: string
  content?: string
  mainAgentSubAgentToolName: string
}

export interface AguiClientCallbacks {
  onRunStarted?: (threadId: string, runId: string) => void
  onTextStart?: (messageId: string) => void
  onTextDelta?: (messageId: string, delta: string) => void
  onTextEnd?: (messageId: string) => void
  onToolCallStart?: (toolCallId: string, toolName: string) => void
  onToolCallArgs?: (toolCallId: string, delta: string) => void
  onToolCallEnd?: (toolCallId: string) => void
  onToolCallResult?: (toolCallId: string, content: string) => void
  onReasoningStart?: (messageId: string) => void
  onReasoningDelta?: (messageId: string, delta: string) => void
  onReasoningEnd?: (messageId: string) => void
  onRunFinished?: (threadId: string, runId: string) => void
  onError?: (message: string, code?: string) => void
  /** 子智能体进度阶段更新（type=subagent_progress） */
  onSubAgentProgress?: (sourceToolCallId: string, agentName: string, stage: string) => void
  /** 子智能体内部事件（type=subagent_event） */
  onSubAgentEvent?: (sourceToolCallId: string, agentName: string, event: SubAgentEventData) => void
  /** 子智能体最终结果（type=subagent_result） */
  onSubAgentResult?: (sourceToolCallId: string, agentName: string, event: SubAgentEventData) => void
}

/**
 * 向后端发送 AG-UI 请求，通过 SSE 流接收事件并回调
 */
export async function runAgent(
  agentId: string,
  input: RunAgentInput,
  callbacks: AguiClientCallbacks,
  signal?: AbortSignal
): Promise<void> {
  const url = buildApiUrl(`/api/ai/agui/run/session/${agentId}`)

  await ssePostJson<AguiEvent, RunAgentInput>(url, {
    data: input,
    signal,
    onMessage: (event) => {
      switch (event.type) {
        case EventType.RUN_STARTED: {
          const e = event as import("../../lib/agui/types").RunStartedEvent
          callbacks.onRunStarted?.(e.threadId, e.runId)
          break
        }
        case EventType.TEXT_MESSAGE_START: {
          const e = event as import("../../lib/agui/types").TextMessageStartEvent
          callbacks.onTextStart?.(e.messageId)
          break
        }
        case EventType.TEXT_MESSAGE_CONTENT: {
          const e = event as import("../../lib/agui/types").TextMessageContentEvent
          callbacks.onTextDelta?.(e.messageId, e.delta)
          break
        }
        case EventType.TEXT_MESSAGE_END: {
          const e = event as import("../../lib/agui/types").TextMessageEndEvent
          callbacks.onTextEnd?.(e.messageId)
          break
        }
        case EventType.TOOL_CALL_START: {
          const e = event as import("../../lib/agui/types").ToolCallStartEvent
          callbacks.onToolCallStart?.(e.toolCallId, e.toolCallName)
          break
        }
        case EventType.TOOL_CALL_ARGS: {
          const e = event as import("../../lib/agui/types").ToolCallArgsEvent
          callbacks.onToolCallArgs?.(e.toolCallId, e.delta)
          break
        }
        case EventType.TOOL_CALL_END: {
          const e = event as import("../../lib/agui/types").ToolCallEndEvent
          callbacks.onToolCallEnd?.(e.toolCallId)
          break
        }
        case EventType.TOOL_CALL_RESULT: {
          const e = event as import("../../lib/agui/types").ToolCallResultEvent
          callbacks.onToolCallResult?.(e.toolCallId, e.content)
          break
        }
        case EventType.REASONING_MESSAGE_START: {
          const e = event as import("../../lib/agui/types").ReasoningMessageStartEvent
          callbacks.onReasoningStart?.(e.messageId)
          break
        }
        case EventType.REASONING_MESSAGE_CONTENT: {
          const e = event as import("../../lib/agui/types").ReasoningMessageContentEvent
          callbacks.onReasoningDelta?.(e.messageId, e.delta)
          break
        }
        case EventType.REASONING_MESSAGE_END: {
          const e = event as import("../../lib/agui/types").ReasoningMessageEndEvent
          callbacks.onReasoningEnd?.(e.messageId)
          break
        }
        case EventType.RUN_FINISHED: {
          const e = event as import("../../lib/agui/types").RunFinishedEvent
          callbacks.onRunFinished?.(e.threadId, e.runId)
          break
        }
        case EventType.RUN_ERROR: {
          const e = event as import("../../lib/agui/types").RunErrorEvent
          callbacks.onError?.(e.message, e.code)
          break
        }
        default: {
          // 解析 RAW 事件中的子智能体消息
          if (event.type === EventType.RAW) {
            const raw = event as import("../../lib/agui/types").BaseEvent & {
              rawEvent?: { type: string; name?: string; stage?: string; eventData?: string; sourceToolCallId?: string; messageId?: string }
            }
            const rawEvent = raw.rawEvent
            if (!rawEvent) break

            if (rawEvent.type === "subagent_event" && rawEvent.name && rawEvent.eventData) {
              try {
                const eventData = JSON.parse(rawEvent.eventData) as SubAgentEventData
                // 使用 sourceToolCallId 定位主智能体的工具调用
                const sourceId = rawEvent.sourceToolCallId ?? ""
                callbacks.onSubAgentEvent?.(sourceId, rawEvent.name, eventData)
              } catch { /* ignore malformed */ }
            } else if (rawEvent.type === "subagent_progress" && rawEvent.name && rawEvent.stage) {
              const sourceId = rawEvent.sourceToolCallId ?? ""
              callbacks.onSubAgentProgress?.(sourceId, rawEvent.name, rawEvent.stage)
            } else if (rawEvent.type === "subagent_result" && rawEvent.name && rawEvent.eventData) {
              try {
                const eventData = JSON.parse(rawEvent.eventData) as SubAgentEventData
                const sourceId = rawEvent.sourceToolCallId ?? ""
                callbacks.onSubAgentResult?.(sourceId, rawEvent.name, eventData)
              } catch { /* ignore malformed */ }
            }
          }
          break
        }
      }
    },
    onError: (error) => {
      callbacks.onError?.(error instanceof Error ? error.message : "SSE 连接异常")
    },
  })
}

import { useState, useCallback } from "react"
import { fetchChatDetail } from "@/api"
import type { ChatMessageDetailItem, MsgContentBlock } from "@/api"
import type { ChatItem, UserMessage, AgentTurn, AssistantStep, ReasoningStep, ToolCallStep, SubAgentData, SubAgentStage, SubAgentToolCall } from "@/lib/agui/types"

export interface UseChatHistoryReturn {
  isLoadingHistory: boolean
  historyError: string | null
  loadHistory: (threadId: string) => Promise<ChatItem[]>
}

/**
 * 加载指定 threadId 的历史聊天记录，并将后端格式转换为前端 ChatItem[]。
 *
 * 后端 Msg content 块类型：
 *  - thinking   → ReasoningStep
 *  - text       → AssistantStep
 *  - tool_use   → ToolCallStep（args 取 content 字段，即 input 的 JSON 字符串）
 *  - tool_result（role=TOOL）→ 找到对应 ToolCallStep，写入 result
 */
export function useChatHistory(): UseChatHistoryReturn {
  const [isLoadingHistory, setIsLoadingHistory] = useState(false)
  const [historyError, setHistoryError] = useState<string | null>(null)

  const loadHistory = useCallback(async (threadId: string): Promise<ChatItem[]> => {
    setIsLoadingHistory(true)
    setHistoryError(null)

    try {
      const records = await fetchChatDetail({ threadId })
      return convertToChatItems(records)
    } catch (err) {
      const msg = err instanceof Error ? err.message : "加载历史记录失败"
      setHistoryError(msg)
      return []
    } finally {
      setIsLoadingHistory(false)
    }
  }, [])

  return { isLoadingHistory, historyError, loadHistory }
}

// ─── 格式转换 ─────────────────────────────────────────────────────────────────

/**
 * 将后端返回的 ChatMessageDetailItem[] 转换为前端 ChatItem[]。
 *
 * 转换规则：
 *  - 两条 USER 消息之间的所有 ASSISTANT/TOOL 合并为一个 AgentTurn
 *    （后端不存 runId，按 USER 切分 round，视觉与流式一致）
 *    - thinking 块  → ReasoningStep
 *    - text 块      → AssistantStep
 *    - tool_use 块  → ToolCallStep（args 取 content 字段，即 input 的 JSON 字符串）
 *  - role=TOOL      → 找到对应 ToolCallStep（按 toolCallId），写入 result
 *                     TOOL 消息本身不单独渲染，附加到所属 AgentTurn
 */
function convertToChatItems(records: ChatMessageDetailItem[]): ChatItem[] {
  const items: ChatItem[] = []

  // 按 messageTime 排序，保证全局时间顺序正确
  // （messageIndex 是每个 runId 内部的局部索引，不能跨 runId 排序）
  const sorted = [...records].sort((a, b) => {
    const ta = new Date(a.messageTime || a.messages.timestamp).getTime()
    const tb = new Date(b.messageTime || b.messages.timestamp).getTime()
    if (ta !== tb) return ta - tb
    return a.messageIndex - b.messageIndex
  })

  // ─── Round 切分策略 ────────────────────────────────────────────────────────
  //
  // 历史接口返回的每条 ASSISTANT / TOOL 是数据库里的独立行（MessagePO），
  // 后端不存 runId，UI 上不能按"每个 record 一个 turn"渲染，否则 5 轮 ReAct
  // 会渲染出 5 个 trigger 胶囊堆叠。
  //
  // 正确做法：按 USER 消息切分回合，两个 USER 之间的所有 ASSISTANT/TOOL
  // 合并为一个 AgentTurn，与流式模式的视觉一致。

  // 标记每条 record 是否为 USER
  const userIdxSet = new Set<number>()
  for (let i = 0; i < sorted.length; i++) {
    const msg = sorted[i].messages
    const role = (msg.role ?? sorted[i].role ?? "").toUpperCase()
    if (role === "USER") userIdxSet.add(i)
  }

  // key = "归属的 USER 在 sorted 中的索引" → AgentTurn
  // 0/负数 → 第一个 USER 之前的孤立消息，单独用 "__orphan__" 桶兜底
  const turnMap = new Map<number, AgentTurn>()
  // key = toolCallId → ToolCallStep（用于写入 tool_result）
  const toolCallStepMap = new Map<string, ToolCallStep>()

  /** 把 record 的 content blocks 追加到 turn.steps */
  const appendToTurn = (turn: AgentTurn, record: ChatMessageDetailItem) => {
    const msg = record.messages
    for (const block of msg.content ?? []) {
      if (block.type === "thinking" && block.thinking) {
        turn.steps.push({
          kind: "reasoning",
          id: `${record.id}-thinking`,
          content: block.thinking,
          status: "done",
        } satisfies ReasoningStep)

      } else if (block.type === "text" && block.text) {
        turn.steps.push({
          kind: "assistant",
          id: `${record.id}-text`,
          content: block.text,
          status: "done",
        } satisfies AssistantStep)

      } else if (block.type === "tool_use" && block.id && block.name) {
        if (toolCallStepMap.has(block.id)) continue
        const args = block.content ?? (block.input ? JSON.stringify(block.input) : "")
        const step: ToolCallStep = {
          kind: "toolcall",
          id: block.id,
          toolName: block.name,
          args,
          status: "done",
        }
        turn.steps.push(step)
        toolCallStepMap.set(block.id, step)

      } else if (block.type === "tool_result" && block.id) {
        // 内嵌 tool_result（如 suspended 占位），跳过非真实结果
        const text = extractToolResultText(block.output)
        if (text === "[Awaiting external execution]") continue
        const existingStep = toolCallStepMap.get(block.id)
        if (existingStep && text) {
          existingStep.result = text
        }
      }
    }
  }

  /** 找到 i 之前最近的 USER index；不存在时返回 -1 */
  const findNearestUserIdx = (i: number): number => {
    for (let j = i; j >= 0; j--) {
      if (userIdxSet.has(j)) return j
    }
    return -1
  }

  // 第一遍：构建 turnMap，并把所有非 USER 消息归到对应 USER 的 turn
  for (let i = 0; i < sorted.length; i++) {
    const record = sorted[i]
    const msg = record.messages
    const role = (msg.role ?? record.role ?? "").toUpperCase()
    if (role === "USER") continue

    const ownerIdx = findNearestUserIdx(i)
    if (ownerIdx < 0) continue // 孤儿（首个 USER 之前的回复），丢弃

    let turn = turnMap.get(ownerIdx)
    if (!turn) {
      turn = {
        id: `${sorted[ownerIdx].id}-turn`,
        steps: [],
        status: "done",
        timestamp: formatTimestamp(sorted[ownerIdx].messageTime || sorted[ownerIdx].messages.timestamp),
      }
      turnMap.set(ownerIdx, turn)
    }
    appendToTurn(turn, record)
  }

  // 第二遍：写入独立 TOOL 消息的 tool_result 与子智能体 SubAgentData
  for (let i = 0; i < sorted.length; i++) {
    const record = sorted[i]
    const msg = record.messages
    const role = (msg.role ?? record.role ?? "").toUpperCase()
    if (role !== "TOOL") continue

    for (const block of msg.content ?? []) {
      if (block.type === "tool_result" && block.id) {
        const step = toolCallStepMap.get(block.id)
        if (step) step.result = extractToolResultText(block.output)
      }
    }

    const toolResultDetail = msg.metadata?.toolResultDetail as ToolResultDetailItem[] | undefined
    if (toolResultDetail?.length) {
      for (const detail of toolResultDetail) {
        const step = toolCallStepMap.get(detail.id)
        if (step && step.toolName.startsWith("agent_")) {
          const subAgentData = buildSubAgentDataFromDetail(detail)
          subAgentData.outputText = step.result || undefined
          step.subAgent = subAgentData
        }
      }
    }
  }

  // 第三遍：按时间顺序产出 items。
  // USER 后才 push 它归属的 turn（如果有 steps），保证 user→turn 配对。
  // 末尾若还有 turn（最后一条 USER 还没配对）也要 push。
  for (let i = 0; i < sorted.length; i++) {
    const record = sorted[i]
    const msg = record.messages
    const role = (msg.role ?? record.role ?? "").toUpperCase()
    if (role !== "USER") continue

    items.push({
      kind: "user",
      id: record.id,
      content: extractTextContent(msg.content),
      timestamp: formatTimestamp(record.messageTime || msg.timestamp),
    } satisfies UserMessage)

    const turn = turnMap.get(i)
    if (turn && turn.steps.length > 0) items.push(turn)
  }

  return items
}

// ─── 工具函数 ─────────────────────────────────────────────────────────────────

/** 后端 toolResultDetail 中单条子智能体调用详情 */
interface ToolResultDetailItem {
  id: string
  name: string
  agentName: string
  sessionId: string
  msgs: SubAgentMsg[]
  chatUsage?: { inputTokens: number; outputTokens: number; time: number; totalTokens: number }
}

/** 子智能体消息（嵌套在 toolResultDetail.msgs 中） */
interface SubAgentMsg {
  id: string
  name: string | null
  role: "ASSISTANT" | "TOOL" | string
  content: MsgContentBlock[]
  metadata: Record<string, unknown>
  timestamp: string
}

/**
 * 从后端 toolResultDetail 单条记录重建前端 SubAgentData。
 *
 * 解析逻辑：
 *  - ASSISTANT 消息中的 tool_use(report_subagent_progress) → 创建新阶段
 *  - ASSISTANT 消息中的其他 tool_use → 当前阶段的工具调用
 *  - TOOL 消息中的 tool_result → 写入对应工具调用的 result
 *  - ASSISTANT 消息中的 text → 当前阶段的文本输出（stage.outputText）
 *  - 子智能体最终输出（subAgent.outputText）取自外层 TOOL 消息的 tool_result output
 */
function buildSubAgentDataFromDetail(detail: ToolResultDetailItem): SubAgentData {
  const stages: SubAgentStage[] = []
  // key = toolCallId → SubAgentToolCall（用于写入 result）
  const toolCallMap = new Map<string, SubAgentToolCall>()

  // 当前阶段引用（新的 report_subagent_progress 会创建新阶段）
  let currentStage: SubAgentStage | null = null

  for (const msg of detail.msgs ?? []) {
    const role = (msg.role ?? "").toUpperCase()

    if (role === "ASSISTANT") {
      for (const block of msg.content ?? []) {
        if (block.type === "tool_use" && block.id && block.name) {
          if (block.name === "report_subagent_progress") {
            // 解析阶段名称
            let stageName = "处理中"
            try {
              const input = block.input ?? (block.content ? JSON.parse(block.content) : {})
              stageName = (input as Record<string, string>).stage || stageName
            } catch { /* ignore */ }

            // 创建新阶段
            const newStage: SubAgentStage = {
              id: block.id,
              stage: stageName,
              status: "done",
              toolCalls: [],
            }
            stages.push(newStage)
            currentStage = newStage
          } else {
            // 业务工具调用，归入当前阶段
            const args = block.content ?? (block.input ? JSON.stringify(block.input) : "")
            const tc: SubAgentToolCall = {
              toolCallId: block.id,
              toolName: block.name,
              args,
            }
            if (currentStage) {
              currentStage.toolCalls.push(tc)
            } else {
              // 没有阶段时创建一个默认阶段
              const defaultStage: SubAgentStage = {
                id: `default-${block.id}`,
                stage: "执行中",
                status: "done",
                toolCalls: [tc],
              }
              stages.push(defaultStage)
              currentStage = defaultStage
            }
            toolCallMap.set(block.id, tc)
          }
        } else if (block.type === "text" && block.text) {
          // 子智能体的文本输出，归入当前阶段的 outputText
          if (currentStage) {
            // 追加到当前阶段（多段文本拼接）
            currentStage.outputText = currentStage.outputText
              ? currentStage.outputText + "\n" + block.text
              : block.text
          }
        }
      }
    } else if (role === "TOOL") {
      // 写入工具调用结果
      for (const block of msg.content ?? []) {
        if (block.type === "tool_result" && block.id) {
          const tc = toolCallMap.get(block.id)
          if (tc) {
            tc.result = extractToolResultText(block.output)
          }
        }
      }
    }
  }

  return {
    agentName: detail.agentName || detail.name || "子智能体",
    stages,
    // outputText 不从 msgs 中取，而是由外层 TOOL 消息的 step.result 提供
    outputText: undefined,
  }
}

/** 从 content 块数组中提取纯文本（USER 消息用） */
function extractTextContent(blocks: MsgContentBlock[]): string {
  if (!blocks?.length) return ""
  for (const block of blocks) {
    if (block.type === "text" && block.text) return block.text
  }
  return ""
}

/** 从 tool_result 的 output 数组中提取文本 */
function extractToolResultText(output: MsgContentBlock["output"]): string {
  if (!output?.length) return ""
  for (const item of output) {
    if (item.type === "text" && item.text) return item.text
  }
  return ""
}

/** 将后端时间字符串格式化为 HH:mm */
function formatTimestamp(ts: string): string {
  if (!ts) return ""
  try {
    const d = new Date(ts)
    if (isNaN(d.getTime())) return ""
    return d.toLocaleTimeString("zh-CN", { hour: "2-digit", minute: "2-digit" })
  } catch {
    return ""
  }
}

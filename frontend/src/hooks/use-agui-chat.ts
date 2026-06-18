import { useCallback, useRef, useState } from "react"
import { runAgent } from "@/lib/agui/agui-client"
import type {
  AguiMessage,
  ChatItem,
  AgentTurn,
  ReasoningStep,
  ToolCallStep,
  AssistantStep,
  TurnStep,
  SubAgentData,
  SubAgentStage,
  SubAgentToolCall,
} from "@/lib/agui/types"

const uuidv4 = () =>
  crypto.randomUUID?.() ??
  "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
    const r = (crypto.getRandomValues(new Uint8Array(1))[0] & 15) >> (c === "x" ? 0 : 2)
    const v = c === "x" ? r : (r & 0x3) | 0x8
    return v.toString(16)
  })
const AGENT_ID = "mainAgent"

function nowTime() {
  return new Date().toLocaleTimeString("zh-CN", { hour: "2-digit", minute: "2-digit" })
}

export interface UseAguiChatReturn {
  items: ChatItem[]
  isLoading: boolean
  error: string | null
  sendMessage: (text: string) => Promise<void>
  /**
   * 提交工具调用结果（HITL ask_user 确认）。
   * @param toolCallId  工具调用 ID（来自 ToolCallStep.id）
   * @param content     用户填写的内容（字符串或 JSON 序列化后的字符串）
   */
  submitToolResult: (toolCallId: string, content: string) => Promise<void>
  clearMessages: () => void
  abort: () => void
  /**
   * 加载历史会话：将指定 threadId 的历史消息替换当前会话内容。
   * @param threadId  历史会话 ID
   * @param historyItems  已转换好的 ChatItem[]
   */
  loadHistory: (threadId: string, historyItems: ChatItem[]) => void
  /** 设置当前工作空间 ID，后续对话将自动关联 */
  setWorkspaceId: (id: string | null) => void
}

/**
 * 管理与 AG-UI 后端的聊天状态。
 *
 * 数据模型：
 *   - UserMessage：用户发送的消息
 *   - AgentTurn：一次 RUN_STARTED→RUN_FINISHED 的完整交互，
 *     内部包含有序的 steps（reasoning / toolcall / assistant）
 */
export function useAguiChat(): UseAguiChatReturn {
  const [items, setItems] = useState<ChatItem[]>([])
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [workspaceId, setWorkspaceId] = useState<string | null>(null)

  const threadIdRef = useRef<string>(uuidv4())
  const abortControllerRef = useRef<AbortController | null>(null)

  // 当前 turn 的 runId，用于定位要更新的 AgentTurn
  const currentRunIdRef = useRef<string | null>(null)

  // 会话版本号：clearMessages 时递增，所有异步回调先校验版本，过期则丢弃
  const sessionVersionRef = useRef<number>(0)

  const abort = useCallback(() => {
    abortControllerRef.current?.abort()
  }, [])

  const clearMessages = useCallback(() => {
    abort()
    // 递增版本号，使所有正在飞行的回调失效
    sessionVersionRef.current += 1
    setItems([])
    setIsLoading(false)
    setError(null)
    currentRunIdRef.current = null
    threadIdRef.current = uuidv4()
  }, [abort])

  /**
   * 加载历史会话：切换 threadId 并替换当前消息列表。
   * 会先中断正在进行的请求，再注入历史内容。
   */
  const loadHistory = useCallback(
    (threadId: string, historyItems: ChatItem[]) => {
      abort()
      sessionVersionRef.current += 1
      currentRunIdRef.current = null
      threadIdRef.current = threadId
      setItems(historyItems)
      setIsLoading(false)
      setError(null)
    },
    [abort]
  )

  // ─── 辅助：更新当前 turn 的某个 step ────────────────────────────────────────

  /** 在当前 turn 中追加一个新 step */
  const appendStep = useCallback((step: TurnStep) => {
    const runId = currentRunIdRef.current
    if (!runId) return
    setItems((prev) =>
      prev.map((item) => {
        if ("steps" in item && item.id === runId) {
          return { ...item, steps: [...item.steps, step] }
        }
        return item
      })
    )
  }, [])

  /** 更新当前 turn 中指定 id + kind 的 step */
  const updateStep = useCallback(
    <T extends TurnStep>(id: string, kind: T["kind"], updater: (step: T) => T) => {
      const runId = currentRunIdRef.current
      if (!runId) return
      setItems((prev) =>
        prev.map((item) => {
          if (!("steps" in item) || item.id !== runId) return item
          return {
            ...item,
            steps: item.steps.map((s) =>
              s.id === id && s.kind === kind ? updater(s as T) : s
            ),
          }
        })
      )
    },
    []
  )

  // ─── 发送消息 ────────────────────────────────────────────────────────────────

  const sendMessage = useCallback(
    async (text: string) => {
      if (!text.trim() || isLoading) return
      setError(null)

      // 1. 追加用户消息
      const userMsgId = uuidv4()
      setItems((prev) => [
        ...prev,
        { kind: "user", id: userMsgId, content: text.trim(), timestamp: nowTime() },
      ])

      // 2. 创建空的 AgentTurn 占位
      const runId = uuidv4()
      currentRunIdRef.current = runId
      const emptyTurn: AgentTurn = {
        id: runId,
        steps: [],
        status: "idle",
        timestamp: nowTime(),
      }
      setItems((prev) => [...prev, emptyTurn])

      // 3. 发起请求
      setIsLoading(true)
      const controller = new AbortController()
      abortControllerRef.current = controller

      // 快照当前会话版本，回调执行时若版本已变则说明会话已被清空，直接丢弃
      const sessionVersion = sessionVersionRef.current

      /** 校验当前回调是否仍属于有效会话 */
      const isStale = () => sessionVersionRef.current !== sessionVersion

      const input = {
        threadId: threadIdRef.current,
        runId,
        // server-side memory 模式：只发当前这条消息，历史由后端维护
        messages: [{ id: userMsgId, role: "user" as const, content: text.trim(), toolCalls: null, toolCallId: null }] as AguiMessage[],
        context: [],
        state: null,
        forwardedProps: workspaceId ? { workspaceId } : null,
      }

      // 缓存在阶段创建之前到达的业务工具调用，key=sourceToolCallId
      const pendingToolCallsMap: Map<string, SubAgentToolCall[]> = new Map()

      try {
        await runAgent(
          AGENT_ID,
          input,
          {
            onRunStarted: () => {
              if (isStale()) return
              setItems((prev) =>
                prev.map((item) =>
                  "steps" in item && item.id === runId
                    ? { ...item, status: "streaming" as const }
                    : item
                )
              )
            },

            // ── Reasoning ──────────────────────────────────────────────────
            onReasoningStart: (messageId) => {
              if (isStale()) return
              const step: ReasoningStep = {
                kind: "reasoning",
                id: messageId,
                content: "",
                status: "streaming",
              }
              appendStep(step)
            },

            onReasoningDelta: (messageId, delta) => {
              if (isStale()) return
              updateStep<ReasoningStep>(messageId, "reasoning", (s) => ({
                ...s,
                content: s.content + delta,
              }))
            },

            onReasoningEnd: (messageId) => {
              if (isStale()) return
              updateStep<ReasoningStep>(messageId, "reasoning", (s) => ({
                ...s,
                status: "done",
              }))
            },

            // ── Tool Call ──────────────────────────────────────────────────
            onToolCallStart: (toolCallId, toolName) => {
              if (isStale()) return
              const step: ToolCallStep = {
                kind: "toolcall",
                id: toolCallId,
                toolName,
                args: "",
                status: "streaming",
                // 子智能体调用：预初始化 subAgent，后续 RAW 事件会填充 agentName
                ...(toolName.startsWith("agent_") ? { subAgent: { agentName: "", stages: [], outputText: undefined } } : {}),
              }
              appendStep(step)
            },

            onToolCallArgs: (toolCallId, delta) => {
              if (isStale()) return
              updateStep<ToolCallStep>(toolCallId, "toolcall", (s) => ({
                ...s,
                args: s.args + delta,
              }))
            },

            onToolCallEnd: (toolCallId) => {
              if (isStale()) return
              setItems((prev) =>
                prev.map((item) => {
                  if (!("steps" in item) || item.id !== runId) return item
                  return {
                    ...item,
                    steps: item.steps.map((s) => {
                      if (s.kind !== "toolcall" || s.id !== toolCallId) return s
                      // 子智能体调用结束：把所有 running 阶段标为 done
                      if (s.toolName.startsWith("agent_") && s.subAgent) {
                        const updatedStages = s.subAgent.stages.map((st) =>
                          st.status === "running" ? { ...st, status: "done" as const } : st
                        )
                        return { ...s, status: "done", subAgent: { ...s.subAgent, stages: updatedStages } }
                      }
                      return { ...s, status: "done" }
                    }),
                  }
                })
              )
            },

            onToolCallResult: (toolCallId, content) => {
              if (isStale()) return
              // TOOL_CALL_RESULT 按 toolCallId 找到对应的 step，写入结果
              updateStep<ToolCallStep>(toolCallId, "toolcall", (s) => ({
                ...s,
                result: content,
              }))
            },

            // ── Text ───────────────────────────────────────────────────────
            onTextStart: (messageId) => {
              if (isStale()) return
              const step: AssistantStep = {
                kind: "assistant",
                id: messageId,
                content: "",
                status: "streaming",
              }
              appendStep(step)
            },

            onTextDelta: (messageId, delta) => {
              if (isStale()) return
              updateStep<AssistantStep>(messageId, "assistant", (s) => ({
                ...s,
                content: s.content + delta,
              }))
            },

            onTextEnd: (messageId) => {
              if (isStale()) return
              updateStep<AssistantStep>(messageId, "assistant", (s) => ({
                ...s,
                status: "done",
              }))
            },

            onRunFinished: () => {
              if (isStale()) return
              setItems((prev) =>
                prev.map((item) =>
                  "steps" in item && item.id === runId
                    ? { ...item, status: "done" as const }
                    : item
                )
              )
              setIsLoading(false)
            },

            // ── 子智能体事件 ────────────────────────────────────────────────
            onSubAgentProgress: (_sourceToolCallId, _agentName, _stage) => {
              // 阶段已在 onSubAgentEvent tool_use report_subagent_progress 时创建
              // 此处仅为广播，无需处理
            },

            onSubAgentEvent: (sourceToolCallId, agentName, event) => {
              if (isStale()) return
              const targetRunId = currentRunIdRef.current
              setItems((prev) =>
                prev.map((item) => {
                  if (!("steps" in item) || item.id !== targetRunId) return item
                  return {
                    ...item,
                    steps: item.steps.map((s) => {
                      if (s.kind !== "toolcall" || s.id !== sourceToolCallId) return s
                      const subAgent: SubAgentData = s.subAgent ?? { agentName, stages: [], outputText: undefined }

                      if (event.type === "tool_use" && event.toolCallId && event.toolName) {
                        // report_subagent_progress：从 args 解析阶段名，创建新阶段
                        if (event.toolName === "report_subagent_progress") {
                          try {
                            const parsedArgs = JSON.parse(event.args ?? "{}") as { stage?: string }
                            const stageName = parsedArgs.stage ?? ""
                            if (!stageName) return s
                            // 把上一个 running 阶段标为 done
                            const updatedStages: SubAgentStage[] = subAgent.stages.map((st) =>
                              st.status === "running" ? { ...st, status: "done" as const } : st
                            )
                            // 取出缓存的业务工具调用归入新阶段
                            const pending = pendingToolCallsMap.get(sourceToolCallId) ?? []
                            pendingToolCallsMap.delete(sourceToolCallId)
                            updatedStages.push({
                              id: event.toolCallId,
                              stage: stageName,
                              status: "running",
                              toolCalls: pending,
                            })
                            return { ...s, subAgent: { ...subAgent, agentName, stages: updatedStages } }
                          } catch {
                            return s
                          }
                        }

                        // 业务工具调用：归入当前 running 阶段，若阶段未创建则缓存
                        const newCall: SubAgentToolCall = {
                          toolCallId: event.toolCallId,
                          toolName: event.toolName,
                          args: event.args ?? "",
                        }
                        const lastRunningIdx = subAgent.stages.findLastIndex((st) => st.status === "running")
                        if (lastRunningIdx === -1) {
                          // 阶段尚未创建，缓存
                          const pending = pendingToolCallsMap.get(sourceToolCallId) ?? []
                          pending.push(newCall)
                          pendingToolCallsMap.set(sourceToolCallId, pending)
                          return s
                        }
                        const updatedStages = subAgent.stages.map((st, idx) =>
                          idx === lastRunningIdx
                            ? { ...st, toolCalls: [...st.toolCalls, newCall] }
                            : st
                        )
                        return { ...s, subAgent: { ...subAgent, agentName, stages: updatedStages } }
                      }

                      if (event.type === "tool_result" && event.toolCallId) {
                        const updatedStages = subAgent.stages.map((st) => ({
                          ...st,
                          toolCalls: st.toolCalls.map((tc) =>
                            tc.toolCallId === event.toolCallId ? { ...tc, result: event.content } : tc
                          ),
                        }))
                        return { ...s, subAgent: { ...subAgent, agentName, stages: updatedStages } }
                      }

                      if (event.type === "text" && event.content) {
                        const lastIdx = subAgent.stages.length - 1
                        if (lastIdx < 0) {
                          return { ...s, subAgent: { ...subAgent, agentName, outputText: (subAgent.outputText ?? "") + event.content } }
                        }
                        const updatedStages = subAgent.stages.map((st, idx) =>
                          idx === lastIdx
                            ? { ...st, status: "done" as const, outputText: (st.outputText ?? "") + event.content }
                            : st
                        )
                        return { ...s, subAgent: { ...subAgent, agentName, stages: updatedStages } }
                      }

                      return s
                    }),
                  }
                })
              )
            },

            onSubAgentResult: (sourceToolCallId, agentName, event) => {
              if (isStale()) return
              const targetRunId = currentRunIdRef.current
              setItems((prev) =>
                prev.map((item) => {
                  if (!("steps" in item) || item.id !== targetRunId) return item
                  return {
                    ...item,
                    steps: item.steps.map((s) => {
                      if (s.kind !== "toolcall" || s.id !== sourceToolCallId) return s
                      const subAgent: SubAgentData = s.subAgent ?? { agentName, stages: [], outputText: undefined }

                      if (event.type === "text" && event.content) {
                        const updatedStages = subAgent.stages.map((st) =>
                          st.status === "running" ? { ...st, status: "done" as const } : st
                        )
                        return { ...s, subAgent: { ...subAgent, agentName, stages: updatedStages, outputText: event.content } }
                      }

                      return s
                    }),
                  }
                })
              )
            },

            onError: (message) => {
              if (isStale()) return
              setError(message)
              setItems((prev) =>
                prev.map((item) =>
                  "steps" in item && item.id === runId
                    ? { ...item, status: "error" as const }
                    : item
                )
              )
              setIsLoading(false)
            },
          },
          controller.signal
        )
      } catch (err) {
        if (isStale()) return
        if ((err as Error)?.name !== "AbortError") {
          const msg = err instanceof Error ? err.message : "请求失败"
          setError(msg)
          setItems((prev) =>
            prev.map((item) =>
              "steps" in item && item.id === runId
                ? { ...item, status: "error" as const }
                : item
            )
          )
        }
        setIsLoading(false)
      }
    },
    [isLoading, appendStep, updateStep]
  )

  // ─── 提交工具调用结果（HITL） ────────────────────────────────────────────────

  const submitToolResult = useCallback(
    async (toolCallId: string, content: string) => {
      if (isLoading) return
      setError(null)

      // 构造 tool 角色消息
      const toolMsgId = uuidv4()
      const toolMessage: AguiMessage = {
        id: toolMsgId,
        role: "tool",
        content,
        toolCalls: null,
        toolCallId,
      }

      // 创建新的 AgentTurn 占位（tool 回调会触发新一轮 agent 运行）
      const runId = uuidv4()
      currentRunIdRef.current = runId
      const emptyTurn: AgentTurn = {
        id: runId,
        steps: [],
        status: "idle",
        timestamp: nowTime(),
      }
      setItems((prev) => [...prev, emptyTurn])

      setIsLoading(true)
      const controller = new AbortController()
      abortControllerRef.current = controller

      const sessionVersion = sessionVersionRef.current
      const isStale = () => sessionVersionRef.current !== sessionVersion

      const input = {
        threadId: threadIdRef.current,
        runId,
        // server-side memory 模式：只发当前这条 tool 消息，历史由后端维护
        messages: [toolMessage],
        context: [],
        state: null,
        forwardedProps: workspaceId ? { workspaceId } : null,
      }

      // 缓存在阶段创建之前到达的业务工具调用，key=sourceToolCallId
      const pendingToolCallsMap: Map<string, SubAgentToolCall[]> = new Map()

      try {
        await runAgent(
          AGENT_ID,
          input,
          {
            onRunStarted: () => {
              if (isStale()) return
              setItems((prev) =>
                prev.map((item) =>
                  "steps" in item && item.id === runId
                    ? { ...item, status: "streaming" as const }
                    : item
                )
              )
            },
            onReasoningStart: (messageId) => {
              if (isStale()) return
              appendStep({ kind: "reasoning", id: messageId, content: "", status: "streaming" })
            },
            onReasoningDelta: (messageId, delta) => {
              if (isStale()) return
              updateStep<ReasoningStep>(messageId, "reasoning", (s) => ({ ...s, content: s.content + delta }))
            },
            onReasoningEnd: (messageId) => {
              if (isStale()) return
              updateStep<ReasoningStep>(messageId, "reasoning", (s) => ({ ...s, status: "done" }))
            },
            onToolCallStart: (tcId, toolName) => {
              if (isStale()) return
              appendStep({
                kind: "toolcall",
                id: tcId,
                toolName,
                args: "",
                status: "streaming",
                // 子智能体调用：预初始化 subAgent，后续 RAW 事件会填充 agentName
                ...(toolName.startsWith("agent_") ? { subAgent: { agentName: "", stages: [], outputText: undefined } } : {}),
              })
            },
            onToolCallArgs: (tcId, delta) => {
              if (isStale()) return
              updateStep<ToolCallStep>(tcId, "toolcall", (s) => ({ ...s, args: s.args + delta }))
            },
            onToolCallEnd: (tcId) => {
              if (isStale()) return
              setItems((prev) =>
                prev.map((item) => {
                  if (!("steps" in item) || item.id !== runId) return item
                  return {
                    ...item,
                    steps: item.steps.map((s) => {
                      if (s.kind !== "toolcall" || s.id !== tcId) return s
                      // 子智能体调用结束：把所有 running 阶段标为 done
                      if (s.toolName.startsWith("agent_") && s.subAgent) {
                        const updatedStages = s.subAgent.stages.map((st) =>
                          st.status === "running" ? { ...st, status: "done" as const } : st
                        )
                        return { ...s, status: "done", subAgent: { ...s.subAgent, stages: updatedStages } }
                      }
                      return { ...s, status: "done" }
                    }),
                  }
                })
              )
            },
            onToolCallResult: (tcId, resultContent) => {
              if (isStale()) return
              updateStep<ToolCallStep>(tcId, "toolcall", (s) => ({ ...s, result: resultContent }))
            },
            onTextStart: (messageId) => {
              if (isStale()) return
              appendStep({ kind: "assistant", id: messageId, content: "", status: "streaming" })
            },
            onTextDelta: (messageId, delta) => {
              if (isStale()) return
              updateStep<AssistantStep>(messageId, "assistant", (s) => ({ ...s, content: s.content + delta }))
            },
            onTextEnd: (messageId) => {
              if (isStale()) return
              updateStep<AssistantStep>(messageId, "assistant", (s) => ({ ...s, status: "done" }))
            },
            onRunFinished: () => {
              if (isStale()) return
              setItems((prev) =>
                prev.map((item) =>
                  "steps" in item && item.id === runId ? { ...item, status: "done" as const } : item
                )
              )
              setIsLoading(false)
            },

            // ── 子智能体事件 ────────────────────────────────────────────────
            onSubAgentProgress: (_sourceToolCallId, _agentName, _stage) => {
              // 阶段已在 onSubAgentEvent tool_use report_subagent_progress 时创建
              // 此处仅为广播，无需处理
            },

            onSubAgentEvent: (sourceToolCallId, agentName, event) => {
              if (isStale()) return
              setItems((prev) =>
                prev.map((item) => {
                  if (!("steps" in item) || item.id !== runId) return item
                  return {
                    ...item,
                    steps: item.steps.map((s) => {
                      if (s.kind !== "toolcall" || s.id !== sourceToolCallId) return s
                      const subAgent: SubAgentData = s.subAgent ?? { agentName, stages: [], outputText: undefined }

                      if (event.type === "tool_use" && event.toolCallId && event.toolName) {
                        // report_subagent_progress：从 args 解析阶段名，创建新阶段
                        if (event.toolName === "report_subagent_progress") {
                          try {
                            const parsedArgs = JSON.parse(event.args ?? "{}") as { stage?: string }
                            const stageName = parsedArgs.stage ?? ""
                            if (!stageName) return s
                            // 把上一个 running 阶段标为 done
                            const updatedStages: SubAgentStage[] = subAgent.stages.map((st) =>
                              st.status === "running" ? { ...st, status: "done" as const } : st
                            )
                            // 取出缓存的业务工具调用归入新阶段
                            const pending = pendingToolCallsMap.get(sourceToolCallId) ?? []
                            pendingToolCallsMap.delete(sourceToolCallId)
                            updatedStages.push({
                              id: event.toolCallId,
                              stage: stageName,
                              status: "running",
                              toolCalls: pending,
                            })
                            return { ...s, subAgent: { ...subAgent, agentName, stages: updatedStages } }
                          } catch {
                            return s
                          }
                        }

                        // 业务工具调用：归入当前 running 阶段，若阶段未创建则缓存
                        const newCall: SubAgentToolCall = {
                          toolCallId: event.toolCallId,
                          toolName: event.toolName,
                          args: event.args ?? "",
                        }
                        const lastRunningIdx = subAgent.stages.findLastIndex((st) => st.status === "running")
                        if (lastRunningIdx === -1) {
                          // 阶段尚未创建，缓存
                          const pending = pendingToolCallsMap.get(sourceToolCallId) ?? []
                          pending.push(newCall)
                          pendingToolCallsMap.set(sourceToolCallId, pending)
                          return s
                        }
                        const updatedStages = subAgent.stages.map((st, idx) =>
                          idx === lastRunningIdx
                            ? { ...st, toolCalls: [...st.toolCalls, newCall] }
                            : st
                        )
                        return { ...s, subAgent: { ...subAgent, agentName, stages: updatedStages } }
                      }

                      if (event.type === "tool_result" && event.toolCallId) {
                        // report_subagent_progress 的结果（"ok"）不需要写入任何工具调用
                        // 只处理业务工具的结果：跨阶段查找 toolCallId 写入
                        const updatedStages = subAgent.stages.map((st) => ({
                          ...st,
                          toolCalls: st.toolCalls.map((tc) =>
                            tc.toolCallId === event.toolCallId ? { ...tc, result: event.content } : tc
                          ),
                        }))
                        return { ...s, subAgent: { ...subAgent, agentName, stages: updatedStages } }
                      }

                      if (event.type === "text" && event.content) {
                        // text 是当前阶段的执行结果，写入最后一个阶段的 outputText 并标为 done
                        const lastIdx = subAgent.stages.length - 1
                        if (lastIdx < 0) {
                          // 没有阶段，写入顶层 outputText
                          return { ...s, subAgent: { ...subAgent, agentName, outputText: (subAgent.outputText ?? "") + event.content } }
                        }
                        const updatedStages = subAgent.stages.map((st, idx) =>
                          idx === lastIdx
                            ? { ...st, status: "done" as const, outputText: (st.outputText ?? "") + event.content }
                            : st
                        )
                        return { ...s, subAgent: { ...subAgent, agentName, stages: updatedStages } }
                      }

                      return s
                    }),
                  }
                })
              )
            },

            onSubAgentResult: (sourceToolCallId, agentName, event) => {
              if (isStale()) return
              setItems((prev) =>
                prev.map((item) => {
                  if (!("steps" in item) || item.id !== runId) return item
                  return {
                    ...item,
                    steps: item.steps.map((s) => {
                      if (s.kind !== "toolcall" || s.id !== sourceToolCallId) return s
                      const subAgent: SubAgentData = s.subAgent ?? { agentName, stages: [], outputText: undefined }

                      if (event.type === "text" && event.content) {
                        // subagent_result 是子智能体最终输出，写入顶层 outputText
                        // 同时把所有 running 阶段标为 done
                        const updatedStages = subAgent.stages.map((st) =>
                          st.status === "running" ? { ...st, status: "done" as const } : st
                        )
                        return { ...s, subAgent: { ...subAgent, agentName, stages: updatedStages, outputText: event.content } }
                      }

                      return s
                    }),
                  }
                })
              )
            },

            onError: (message) => {
              if (isStale()) return
              setError(message)
              setItems((prev) =>
                prev.map((item) =>
                  "steps" in item && item.id === runId ? { ...item, status: "error" as const } : item
                )
              )
              setIsLoading(false)
            },
          },
          controller.signal
        )
      } catch (err) {
        if (isStale()) return
        if ((err as Error)?.name !== "AbortError") {
          const msg = err instanceof Error ? err.message : "请求失败"
          setError(msg)
          setItems((prev) =>
            prev.map((item) =>
              "steps" in item && item.id === runId ? { ...item, status: "error" as const } : item
            )
          )
        }
        setIsLoading(false)
      }
    },
    [isLoading, appendStep, updateStep]
  )

  return { items, isLoading, error, sendMessage, submitToolResult, clearMessages, abort, loadHistory, setWorkspaceId }
}

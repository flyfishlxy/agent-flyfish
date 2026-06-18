import { useRef, useState, useCallback, useEffect } from "react"
import { XIcon, BrainIcon, WrenchIcon } from "lucide-react"
import { Button } from "@/components/ui/button"
import { cn } from "@/lib/utils"
import type { AgentTurn, ReasoningStep, ToolCallStep } from "@/lib/agui/types"
import { INLINE_TOOL_NAMES } from "./steps/inline-tool-names"
import { ToolCallStepView } from "./steps/tool-call-step"

const PANEL_MIN_WIDTH = 240
const PANEL_MAX_WIDTH = 720
const PANEL_DEFAULT_WIDTH = 288 // w-72

interface TurnDetailPanelProps {
  turn: AgentTurn | null
  onClose: () => void
}

/**
 * 右侧详情面板，支持左边缘拖拽调整宽度
 */
function TurnDetailPanel({ turn, onClose }: TurnDetailPanelProps) {
  const [width, setWidth] = useState(PANEL_DEFAULT_WIDTH)
  const isDragging = useRef(false)
  const startX = useRef(0)
  const startWidth = useRef(PANEL_DEFAULT_WIDTH)

  const onMouseDown = useCallback((e: React.MouseEvent) => {
    e.preventDefault()
    isDragging.current = true
    startX.current = e.clientX
    startWidth.current = width
    document.body.style.cursor = "col-resize"
    document.body.style.userSelect = "none"
  }, [width])

  useEffect(() => {
    const onMouseMove = (e: MouseEvent) => {
      if (!isDragging.current) return
      // 向左拖 → 面板变宽（startX - e.clientX 为正）
      const delta = startX.current - e.clientX
      const next = Math.min(PANEL_MAX_WIDTH, Math.max(PANEL_MIN_WIDTH, startWidth.current + delta))
      setWidth(next)
    }
    const onMouseUp = () => {
      if (!isDragging.current) return
      isDragging.current = false
      document.body.style.cursor = ""
      document.body.style.userSelect = ""
    }
    document.addEventListener("mousemove", onMouseMove)
    document.addEventListener("mouseup", onMouseUp)
    return () => {
      document.removeEventListener("mousemove", onMouseMove)
      document.removeEventListener("mouseup", onMouseUp)
    }
  }, [])

  if (!turn) return null

  const detailSteps = turn.steps.filter(
    (s): s is ReasoningStep | ToolCallStep =>
      s.kind === "reasoning" ||
      (s.kind === "toolcall" && !INLINE_TOOL_NAMES.has(s.toolName))
  )

  if (detailSteps.length === 0) return null

  return (
    <div
      className="relative flex shrink-0 flex-col border-l border-border/60 bg-muted/20"
      style={{ width }}
    >
      {/* 拖拽手柄：覆盖左边缘，鼠标悬停变 col-resize */}
      <div
        onMouseDown={onMouseDown}
        className="absolute left-0 top-0 z-10 h-full w-1 cursor-col-resize transition-colors hover:bg-primary/30 active:bg-primary/50"
        title="拖拽调整宽度"
      />

      {/* 面板头 */}
      <div className="flex h-10 shrink-0 items-center justify-between border-b border-border/40 px-4">
        <span className="text-xs font-medium text-muted-foreground">推理详情</span>
        <Button
          variant="ghost"
          size="icon"
          onClick={onClose}
          className="size-6 text-muted-foreground hover:text-foreground"
        >
          <XIcon className="size-3.5" />
        </Button>
      </div>

      {/* 内容区 */}
      <div className="flex flex-1 flex-col gap-4 overflow-y-auto px-4 py-4">
        {detailSteps.map((step) =>
          step.kind === "reasoning" ? (
            <ReasoningSection key={step.id} step={step} />
          ) : (
            <ToolCallSection key={step.id} step={step} />
          )
        )}
      </div>
    </div>
  )
}

// ─── 思考区块 ─────────────────────────────────────────────────────────────────

function ReasoningSection({ step }: { step: ReasoningStep }) {
  const isStreaming = step.status === "streaming"

  return (
    <div className="flex flex-col gap-2">
      <div className="flex items-center gap-1.5">
        <BrainIcon className="size-3 text-violet-400 shrink-0" />
        <span className="text-xs font-medium text-muted-foreground">
          {isStreaming ? "思考中…" : "思考过程"}
        </span>
        {isStreaming && (
          <span className="flex gap-0.5 ml-0.5">
            <span className="size-1 animate-bounce rounded-full bg-violet-400 [animation-delay:0ms]" />
            <span className="size-1 animate-bounce rounded-full bg-violet-400 [animation-delay:120ms]" />
            <span className="size-1 animate-bounce rounded-full bg-violet-400 [animation-delay:240ms]" />
          </span>
        )}
      </div>
      <div className="rounded-lg border border-violet-100 bg-violet-50/40 px-3 py-2.5 dark:border-violet-900/40 dark:bg-violet-950/20">
        <p className="whitespace-pre-wrap text-xs leading-relaxed text-muted-foreground">
          {step.content}
          {isStreaming && (
            <span className="ml-0.5 inline-block h-2.5 w-0.5 animate-pulse rounded-full bg-violet-400 align-middle" />
          )}
        </p>
      </div>
    </div>
  )
}

// ─── 工具调用区块 ─────────────────────────────────────────────────────────────

function ToolCallSection({ step }: { step: ToolCallStep }) {
  return (
    <div className="flex flex-col gap-2">
      <div className="flex items-center gap-1.5">
        <WrenchIcon className="size-3 text-muted-foreground shrink-0" />
        <span className="text-xs font-medium text-muted-foreground">工具调用</span>
      </div>
      <ToolCallStepView step={step} compact />
    </div>
  )
}

// ─── 左侧触发标签（嵌入消息流中） ────────────────────────────────────────────

interface TurnDetailTriggerProps {
  turn: AgentTurn
  isActive: boolean
  onClick: () => void
}

/**
 * 嵌在正文上方的小标签，点击打开/关闭右侧面板
 * 参考截图中"已经完成思考 >"的样式
 */
function TurnDetailTrigger({ turn, isActive, onClick }: TurnDetailTriggerProps) {
  const detailSteps = turn.steps.filter(
    (s): s is ReasoningStep | ToolCallStep =>
      s.kind === "reasoning" ||
      (s.kind === "toolcall" && !INLINE_TOOL_NAMES.has(s.toolName))
  )

  if (detailSteps.length === 0) return null

  const reasoningCount = detailSteps.filter((s) => s.kind === "reasoning").length
  const toolCallCount = detailSteps.filter((s) => s.kind === "toolcall" && !s.toolName.startsWith("agent_")).length
  const subAgentCount = detailSteps.filter((s) => s.kind === "toolcall" && s.toolName.startsWith("agent_")).length
  const isAnyStreaming = detailSteps.some((s) => s.status === "streaming")

  // 生成摘要文字
  const parts: string[] = []
  if (reasoningCount > 0) parts.push(isAnyStreaming ? "思考中" : "已完成思考")
  if (subAgentCount > 0) {
    const names = detailSteps
      .filter((s): s is import("@/lib/agui/types").ToolCallStep => s.kind === "toolcall" && s.toolName.startsWith("agent_"))
      .map((s) => s.subAgent?.agentName || s.toolName.replace(/^agent_/, "").replace(/_/g, " "))
    parts.push(`调用了${names.join("、")}`)
  }
  if (toolCallCount > 0) parts.push(`调用了 ${toolCallCount} 个工具`)
  const label = parts.join(" · ")

  return (
    <button
      onClick={onClick}
      className={cn(
        "flex w-fit items-center gap-1.5 rounded-full px-3 py-1 text-xs transition-colors",
        isActive
          ? "bg-primary/10 text-primary"
          : "bg-muted/60 text-muted-foreground hover:bg-muted hover:text-foreground"
      )}
    >
      <BrainIcon className="size-3 shrink-0" />
      <span>{label}</span>
      {isAnyStreaming ? (
        <span className="flex gap-0.5">
          <span className="size-1 animate-bounce rounded-full bg-current [animation-delay:0ms]" />
          <span className="size-1 animate-bounce rounded-full bg-current [animation-delay:120ms]" />
          <span className="size-1 animate-bounce rounded-full bg-current [animation-delay:240ms]" />
        </span>
      ) : (
        <span className="text-muted-foreground/60">›</span>
      )}
    </button>
  )
}

export { TurnDetailPanel, TurnDetailTrigger }

import { WrenchIcon, CheckCircle2Icon, LoaderCircleIcon } from "lucide-react"
import { cn } from "@/lib/utils"
import type { ToolCallStep } from "@/lib/agui/types"
import { AskUserCard } from "./ask-user-card"
import { SubAgentStepView } from "./sub-agent-step"

interface ToolCallStepProps {
  step: ToolCallStep
  /** compact=true 用于右侧面板，false 用于左侧主区 */
  compact?: boolean
  /** 提交工具调用结果（仅 ask_user 等交互类工具使用） */
  onToolResult?: (toolCallId: string, content: string) => void
}

/**
 * 工具调用卡片
 * - agent_ 前缀：子智能体调用 → SubAgentStepView
 * - ask_user：专属交互卡片
 * - 其他：通用紧凑/内联卡片
 */
function ToolCallStepView({ step, compact = false, onToolResult }: ToolCallStepProps) {
  const isStreaming = step.status === "streaming"

  // 子智能体调用
  if (step.toolName.startsWith("agent_")) {
    return <SubAgentStepView step={step} compact={compact} />
  }

  if (compact) {
    return <ToolCallCompact step={step} isStreaming={isStreaming} />
  }

  // ask_user：专属交互卡片
  if (step.toolName === "ask_user") {
    return <AskUserCard step={step} onSubmit={onToolResult} />
  }

  // 其他交互类工具：通用内联卡片
  return <ToolCallInline step={step} isStreaming={isStreaming} />
}

// ─── 右侧面板紧凑卡片 ─────────────────────────────────────────────────────────

function ToolCallCompact({ step, isStreaming }: { step: ToolCallStep; isStreaming: boolean }) {
  return (
    <div className="flex flex-col gap-1.5">
      {/* 标题行 */}
      <div className="flex items-center gap-1.5">
        {isStreaming ? (
          <LoaderCircleIcon className="size-3 animate-spin text-amber-500 shrink-0" />
        ) : (
          <CheckCircle2Icon className="size-3 text-emerald-500 shrink-0" />
        )}
        <span className="font-mono text-xs font-medium text-foreground/80">{step.toolName}</span>
        <span className="ml-auto text-xs text-muted-foreground/60">
          {isStreaming ? "执行中…" : "已完成"}
        </span>
      </div>

      {/* 参数 */}
      {step.args && (
        <div className="rounded-lg bg-muted/40 px-2.5 py-1.5 ring-1 ring-border/30">
          <p className="font-mono text-xs leading-relaxed text-muted-foreground break-all">
            {step.args}
            {isStreaming && (
              <span className="ml-0.5 inline-block h-2.5 w-0.5 animate-pulse rounded-full bg-amber-400 align-middle" />
            )}
          </p>
        </div>
      )}

      {/* 返回结果 */}
      {step.result && (
        <div className="flex flex-col gap-1">
          <span className="text-xs text-muted-foreground/60">返回结果</span>
          <div className="rounded-lg bg-muted/40 px-2.5 py-1.5 ring-1 ring-border/30">
            <p className="font-mono text-xs leading-relaxed text-muted-foreground break-all">
              {step.result}
            </p>
          </div>
        </div>
      )}
    </div>
  )
}

// ─── 左侧主区内联卡片（交互类工具） ──────────────────────────────────────────

function ToolCallInline({ step, isStreaming }: { step: ToolCallStep; isStreaming: boolean }) {
  return (
    <div
      className={cn(
        "flex flex-col gap-2 rounded-xl border px-3.5 py-3",
        isStreaming
          ? "border-amber-200/70 bg-amber-50/40 dark:border-amber-800/40 dark:bg-amber-950/20"
          : "border-border/60 bg-muted/30"
      )}
    >
      <div className="flex items-center gap-2">
        {isStreaming ? (
          <LoaderCircleIcon className="size-3.5 animate-spin text-amber-500" />
        ) : (
          <CheckCircle2Icon className="size-3.5 text-emerald-500" />
        )}
        <WrenchIcon className="size-3 text-muted-foreground" />
        <span className="text-xs font-medium text-foreground">
          {isStreaming ? "等待交互…" : "交互完成"}
        </span>
        <span className="ml-auto rounded-md bg-muted px-1.5 py-0.5 font-mono text-xs text-muted-foreground">
          {step.toolName}
        </span>
      </div>

      {step.args && (
        <div className="rounded-lg bg-background/60 px-3 py-2 ring-1 ring-border/40">
          <p className="font-mono text-xs leading-relaxed text-muted-foreground break-all">
            {step.args}
          </p>
        </div>
      )}

      {step.result && (
        <div className="flex flex-col gap-1">
          <span className="text-xs text-muted-foreground/70">返回结果</span>
          <div className="rounded-lg bg-background/60 px-3 py-2 ring-1 ring-border/40">
            <p className="font-mono text-xs leading-relaxed text-muted-foreground break-all">
              {step.result}
            </p>
          </div>
        </div>
      )}
    </div>
  )
}

export { ToolCallStepView }

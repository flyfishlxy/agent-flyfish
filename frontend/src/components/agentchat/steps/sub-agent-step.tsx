import { useState } from "react"
import {
  BotIcon,
  ChevronDownIcon,
  ChevronRightIcon,
  CheckCircle2Icon,
  LoaderCircleIcon,
  WrenchIcon,
  FileTextIcon,
} from "lucide-react"
import { cn } from "@/lib/utils"
import type { ToolCallStep, SubAgentStage, SubAgentToolCall } from "@/lib/agui/types"

interface SubAgentStepProps {
  step: ToolCallStep
  compact?: boolean
}

/**
 * 子智能体调用卡片（toolName 以 agent_ 开头）
 *
 * 展开后按阶段分组：
 *   ● 正在查询月度结余统计数据
 *     └─ query_monthly_balance  {"month":"2026-01"}  → 结果
 *   ● 正在查询住院结余分析数据
 *     └─ query_monthly_support  {"month":"2026-01"}  → 结果
 */
function SubAgentStepView({ step, compact = false }: SubAgentStepProps) {
  const [expanded, setExpanded] = useState(false)
  const isStreaming = step.status === "streaming"
  const subAgent = step.subAgent

  const displayName = (subAgent?.agentName || null) ?? formatAgentToolName(step.toolName)
  const currentStage = subAgent?.stages.findLast((s) => s.status === "running")?.stage

  return (
    <div
      className={cn(
        "flex flex-col rounded-xl border transition-colors",
        isStreaming
          ? "border-indigo-200/70 bg-indigo-50/40 dark:border-indigo-800/40 dark:bg-indigo-950/20"
          : "border-border/60 bg-muted/20"
      )}
    >
      {/* ── 标题行 ── */}
      <button
        type="button"
        onClick={() => setExpanded((v) => !v)}
        className="flex w-full items-center gap-2.5 px-3.5 py-3 text-left"
      >
        {isStreaming ? (
          <LoaderCircleIcon className="size-4 shrink-0 animate-spin text-indigo-500" />
        ) : (
          <CheckCircle2Icon className="size-4 shrink-0 text-emerald-500" />
        )}

        <div className="flex size-6 shrink-0 items-center justify-center rounded-md bg-indigo-100 dark:bg-indigo-900/40">
          <BotIcon className="size-3.5 text-indigo-600 dark:text-indigo-400" />
        </div>

        <div className="flex min-w-0 flex-1 flex-col gap-0.5">
          <span className="text-xs font-medium text-foreground">{displayName}</span>
          {currentStage && isStreaming && (
            <span className="flex items-center gap-1 truncate text-xs text-muted-foreground">
              <span className="inline-flex gap-0.5">
                <span className="size-1 animate-bounce rounded-full bg-indigo-400 [animation-delay:0ms]" />
                <span className="size-1 animate-bounce rounded-full bg-indigo-400 [animation-delay:120ms]" />
                <span className="size-1 animate-bounce rounded-full bg-indigo-400 [animation-delay:240ms]" />
              </span>
              {currentStage}
            </span>
          )}
          {!isStreaming && subAgent && subAgent.stages.length > 0 && (
            <span className="text-xs text-muted-foreground">
              共 {subAgent.stages.length} 个阶段
            </span>
          )}
        </div>

        {expanded
          ? <ChevronDownIcon className="size-3.5 shrink-0 text-muted-foreground/60" />
          : <ChevronRightIcon className="size-3.5 shrink-0 text-muted-foreground/60" />
        }
      </button>

      {/* ── 展开内容：按阶段分组的时间线 ── */}
      {expanded && subAgent && (subAgent.stages.length > 0 || subAgent.outputText) && (
        <div className="border-t border-border/40 px-3.5 pb-4 pt-3">
          {/* 阶段时间线 */}
          {subAgent.stages.length > 0 && (
            <div className="flex flex-col">
              {subAgent.stages.map((stage, stageIdx) => (
                <StageGroup
                  key={stage.id}
                  stage={stage}
                  isLast={stageIdx === subAgent.stages.length - 1}
                  isRunning={isStreaming && stage.status === "running"}
                  compact={compact}
                />
              ))}
            </div>
          )}

          {/* 子智能体最终输出（分割线 + 结果区域） */}
          {subAgent.outputText && (
            <SubAgentOutputSection text={subAgent.outputText} />
          )}
        </div>
      )}
    </div>
  )
}

// ─── 单个阶段组（阶段标题 + 该阶段的工具调用） ────────────────────────────────

function StageGroup({
  stage,
  isLast,
  isRunning,
  compact,
}: {
  stage: SubAgentStage
  isLast: boolean
  isRunning: boolean
  compact: boolean
}) {
  const isDone = stage.status === "done"

  return (
    <div className="flex gap-2.5">
      {/* 左侧竖线 + 圆点 */}
      <div className="flex flex-col items-center pt-0.5">
        <div
          className={cn(
            "size-2 shrink-0 rounded-full border-2",
            isDone
              ? "border-emerald-400 bg-emerald-400"
              : "border-indigo-400 bg-indigo-400"
          )}
        />
        {!isLast && (
          <div className={cn(
            "mt-1 w-px flex-1",
            isDone ? "bg-emerald-200/60 dark:bg-emerald-800/40" : "bg-indigo-200/60 dark:bg-indigo-800/40"
          )} />
        )}
      </div>

      {/* 右侧内容 */}
      <div className={cn("flex min-w-0 flex-1 flex-col gap-2", !isLast && "pb-4")}>
        {/* 阶段标题 */}
        <div className="flex items-center gap-1.5">
          <span
            className={cn(
              "text-xs font-medium",
              isDone ? "text-foreground/80" : "text-indigo-600 dark:text-indigo-400"
            )}
          >
            {stage.stage}
          </span>
          {isRunning && (
            <span className="inline-flex gap-0.5">
              <span className="size-1 animate-bounce rounded-full bg-indigo-400 [animation-delay:0ms]" />
              <span className="size-1 animate-bounce rounded-full bg-indigo-400 [animation-delay:120ms]" />
              <span className="size-1 animate-bounce rounded-full bg-indigo-400 [animation-delay:240ms]" />
            </span>
          )}
        </div>

        {/* 该阶段的工具调用 */}
        {stage.toolCalls.length > 0 && (
          <div className="flex flex-col gap-1.5">
            {stage.toolCalls.map((tc) => (
              <ToolCallRow key={tc.toolCallId} toolCall={tc} compact={compact} />
            ))}
          </div>
        )}

        {/* 该阶段的文本输出：可展开/折叠，折叠时只显示标题 */}
        {stage.outputText && (
          <TextOutputRow text={stage.outputText} />
        )}
      </div>
    </div>
  )
}

// ─── 工具调用行（可展开参数和结果） ──────────────────────────────────────────

function ToolCallRow({
  toolCall,
  compact,
}: {
  toolCall: SubAgentToolCall
  compact: boolean
}) {
  const [open, setOpen] = useState(false)
  const hasResult = !!toolCall.result

  // 格式化参数：尝试 JSON 美化，失败则原样
  const formattedArgs = (() => {
    try {
      return JSON.stringify(JSON.parse(toolCall.args), null, 2)
    } catch {
      return toolCall.args
    }
  })()

  // 格式化结果：截断过长内容
  const formattedResult = (() => {
    if (!toolCall.result) return ""
    try {
      const parsed = JSON.parse(toolCall.result)
      const str = JSON.stringify(parsed, null, 2)
      return str.length > 500 ? str.slice(0, 500) + "\n…（内容已截断）" : str
    } catch {
      const s = toolCall.result
      return s.length > 500 ? s.slice(0, 500) + "…（内容已截断）" : s
    }
  })()

  return (
    <div className="rounded-lg border border-border/40 bg-background/50">
      {/* 标题行 */}
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        className="flex w-full items-center gap-2 px-2.5 py-2 text-left"
      >
        {hasResult
          ? <CheckCircle2Icon className="size-3 shrink-0 text-emerald-500" />
          : <LoaderCircleIcon className="size-3 shrink-0 animate-spin text-amber-500" />
        }
        <WrenchIcon className="size-3 shrink-0 text-muted-foreground/50" />
        <span className="flex-1 truncate font-mono text-xs text-foreground/80">
          {toolCall.toolName}
        </span>
        {open
          ? <ChevronDownIcon className="size-3 shrink-0 text-muted-foreground/40" />
          : <ChevronRightIcon className="size-3 shrink-0 text-muted-foreground/40" />
        }
      </button>

      {/* 展开：参数 + 结果 */}
      {open && (
        <div className="border-t border-border/30 px-2.5 pb-2.5 pt-2 flex flex-col gap-2">
          {/* 参数 */}
          {toolCall.args && (
            <div className="flex flex-col gap-1">
              <span className="text-xs text-muted-foreground/60">参数</span>
              <pre className="overflow-x-auto rounded bg-muted/50 px-2 py-1.5 font-mono text-xs leading-relaxed text-muted-foreground whitespace-pre-wrap break-all">
                {formattedArgs}
              </pre>
            </div>
          )}

          {/* 结果 */}
          {hasResult && !compact && (
            <div className="flex flex-col gap-1">
              <span className="text-xs text-muted-foreground/60">结果</span>
              <pre className="overflow-x-auto rounded bg-muted/50 px-2 py-1.5 font-mono text-xs leading-relaxed text-muted-foreground whitespace-pre-wrap break-all">
                {formattedResult}
              </pre>
            </div>
          )}
          {hasResult && compact && (
            <div className="flex flex-col gap-1">
              <span className="text-xs text-muted-foreground/60">结果</span>
              <div className="rounded bg-muted/50 px-2 py-1.5">
                <p
                  className="font-mono text-xs text-muted-foreground break-all overflow-hidden"
                  style={{ display: "-webkit-box", WebkitLineClamp: 10, WebkitBoxOrient: "vertical" }}
                >
                  {formattedResult}
                </p>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  )
}

// ─── 文本输出行（可展开/折叠） ────────────────────────────────────────────────

function TextOutputRow({ text }: { text: string }) {
  const [open, setOpen] = useState(false)

  return (
    <div className="rounded-lg border border-border/40 bg-background/50">
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        className="flex w-full items-center gap-2 px-2.5 py-2 text-left"
      >
        <CheckCircle2Icon className="size-3 shrink-0 text-emerald-500" />
        <span className="flex-1 text-xs text-foreground/80">文本内容</span>
        {open
          ? <ChevronDownIcon className="size-3 shrink-0 text-muted-foreground/40" />
          : <ChevronRightIcon className="size-3 shrink-0 text-muted-foreground/40" />
        }
      </button>

      {open && (
        <div className="max-h-48 overflow-y-auto border-t border-border/30 px-2.5 pb-2.5 pt-2">
          <p className="font-mono text-xs leading-relaxed text-muted-foreground whitespace-pre-wrap break-all">
            {text}
          </p>
        </div>
      )}
    </div>
  )
}

// ─── 子智能体最终输出区域（分割线 + 可展开/折叠） ──────────────────────────────

function SubAgentOutputSection({ text }: { text: string }) {
  const [open, setOpen] = useState(true)

  return (
    <div className="mt-4 flex flex-col gap-2">
      {/* 分割线 */}
      <div className="flex items-center gap-2">
        <div className="h-px flex-1 bg-border/60" />
        <span className="text-xs text-muted-foreground/60">调用结果</span>
        <div className="h-px flex-1 bg-border/60" />
      </div>

      {/* 结果卡片 */}
      <div className="rounded-lg border border-emerald-200/60 bg-emerald-50/30 dark:border-emerald-800/40 dark:bg-emerald-950/20">
        <button
          type="button"
          onClick={() => setOpen((v) => !v)}
          className="flex w-full items-center gap-2 px-3 py-2.5 text-left"
        >
          <FileTextIcon className="size-3.5 shrink-0 text-emerald-500" />
          <span className="flex-1 text-xs font-medium text-foreground/80">子智能体输出</span>
          {open
            ? <ChevronDownIcon className="size-3.5 shrink-0 text-muted-foreground/40" />
            : <ChevronRightIcon className="size-3.5 shrink-0 text-muted-foreground/40" />
          }
        </button>

        {open && (
          <div className="max-h-64 overflow-y-auto border-t border-emerald-200/40 px-3 pb-3 pt-2 dark:border-emerald-800/30">
            <p className="text-xs leading-relaxed text-muted-foreground whitespace-pre-wrap break-words">
              {text}
            </p>
          </div>
        )}
      </div>
    </div>
  )
}

function formatAgentToolName(toolName: string): string {
  return toolName.replace(/^agent_/, "").replace(/_/g, " ")
}

export { SubAgentStepView }

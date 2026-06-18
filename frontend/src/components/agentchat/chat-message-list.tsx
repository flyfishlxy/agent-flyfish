import { useEffect, useRef } from "react"
import { BotIcon } from "lucide-react"
import type {
  ChatItem,
  AgentTurn,
  ToolCallStep,
  AssistantStep,
  UserMessage,
} from "@/lib/agui/types"
import { AssistantStepView } from "./steps/assistant-step"
import { INLINE_TOOL_NAMES } from "./steps/inline-tool-names"
import { ToolCallStepView } from "./steps/tool-call-step"
import { TurnDetailTrigger } from "./turn-detail-panel"

type ChatMessageListProps = {
  items: ChatItem[]
  isLoading?: boolean
  activeTurnId: string | null
  onTurnClick: (turn: AgentTurn) => void
  onToolResult?: (toolCallId: string, content: string) => void
}

function ChatMessageList({ items, isLoading, activeTurnId, onTurnClick, onToolResult }: ChatMessageListProps) {
  const bottomRef = useRef<HTMLDivElement>(null)
  const lastItem = items.at(-1)

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: "smooth" })
  }, [items])

  return (
    <div className="flex flex-1 flex-col gap-5 overflow-y-auto px-6 py-6">
      {items.map((item) => {
        if (isUserMessage(item)) {
          return (
            <UserMessageItem
              key={item.id}
              content={item.content}
              timestamp={item.timestamp}
            />
          )
        }

        if (!isAgentTurn(item)) return null

        return (
          <AgentTurnItem
            key={item.id}
            turn={item}
            isActive={activeTurnId === item.id}
            onDetailClick={() => onTurnClick(item)}
            onToolResult={onToolResult}
          />
        )
      })}

      {isLoading &&
        lastItem &&
        isUserMessage(lastItem) && <TypingIndicator />}

      <div ref={bottomRef} />
    </div>
  )
}

function isUserMessage(item: ChatItem): item is UserMessage {
  return "kind" in item && item.kind === "user"
}

function isAgentTurn(item: ChatItem): item is AgentTurn {
  return "steps" in item
}

// ─── 用户消息 ─────────────────────────────────────────────────────────────────

function UserMessageItem({ content, timestamp }: { content: string; timestamp: string }) {
  return (
    <div className="flex flex-row-reverse gap-3">
      <div className="flex max-w-[72%] flex-col items-end gap-1.5">
        <div className="rounded-2xl rounded-tr-sm bg-primary px-4 py-3 text-sm leading-relaxed text-primary-foreground">
          <span className="whitespace-pre-wrap">{content}</span>
        </div>
        <span className="px-1 text-xs text-muted-foreground/50">{timestamp}</span>
      </div>
    </div>
  )
}

// ─── 智能体回合 ───────────────────────────────────────────────────────────────

function AgentTurnItem({
  turn,
  isActive,
  onDetailClick,
  onToolResult,
}: {
  turn: AgentTurn
  isActive: boolean
  onDetailClick: () => void
  onToolResult?: (toolCallId: string, content: string) => void
}) {
  if (turn.steps.length === 0) return null

  // 左侧只渲染：正文 + 特殊工具调用（ask_user 等）
  const inlineSteps = turn.steps.filter(
    (s) =>
      s.kind === "assistant" ||
      (s.kind === "toolcall" && INLINE_TOOL_NAMES.has(s.toolName))
  ) as (AssistantStep | ToolCallStep)[]

  return (
    <div className="flex gap-3">
      {/* 头像 */}
      <div className="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary/8 ring-1 ring-primary/15 mt-0.5">
        <BotIcon className="size-3.5 text-primary/70" />
      </div>

      <div className="flex max-w-[72%] flex-col gap-2">
        {/* 思考/工具调用触发标签（点击展开右侧面板） */}
        <TurnDetailTrigger turn={turn} isActive={isActive} onClick={onDetailClick} />

        {/* 正文 + 交互类工具调用 */}
        {inlineSteps.map((step) =>
          step.kind === "assistant" ? (
            <AssistantStepView key={step.id} step={step} />
          ) : (
            <ToolCallStepView key={step.id} step={step} compact={false} onToolResult={onToolResult} />
          )
        )}

        <span className="px-1 text-xs text-muted-foreground/50">{turn.timestamp}</span>
      </div>
    </div>
  )
}

// ─── 打字指示器 ───────────────────────────────────────────────────────────────

function TypingIndicator() {
  return (
    <div className="flex gap-3">
      <div className="flex size-7 shrink-0 items-center justify-center rounded-lg bg-primary/8 ring-1 ring-primary/15 mt-0.5">
        <BotIcon className="size-3.5 text-primary/70" />
      </div>
      <div className="flex items-center gap-1 rounded-2xl rounded-tl-sm bg-muted/60 px-4 py-3 ring-1 ring-border/40">
        <span className="size-1.5 animate-bounce rounded-full bg-muted-foreground/50 [animation-delay:0ms]" />
        <span className="size-1.5 animate-bounce rounded-full bg-muted-foreground/50 [animation-delay:150ms]" />
        <span className="size-1.5 animate-bounce rounded-full bg-muted-foreground/50 [animation-delay:300ms]" />
      </div>
    </div>
  )
}

export { ChatMessageList }

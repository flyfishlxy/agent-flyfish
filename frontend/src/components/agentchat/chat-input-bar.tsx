import { forwardRef, useEffect, useImperativeHandle, useRef, useState } from "react"
import {
  SendHorizonalIcon,
  SquareIcon,
  SparklesIcon,
  BotIcon,
  XIcon,
} from "lucide-react"
import { SkillPicker } from "@/components/agentchat/skill-picker"
import { type SkillItem } from "@/api"
import { cn } from "@/lib/utils"

// ─── ChatInputBar ────────────────────────────────────────────────────────────

type ChatInputBarHandle = {
  /** 聚焦输入框（欢迎页点击建议卡片后调用） */
  focus: () => void
}

type ChatInputBarProps = {
  onSend?: (text: string) => void
  value?: string
  onChange?: (value: string) => void
  isLoading?: boolean
  onAbort?: () => void
  /** 当前选中的专家（子智能体），选中后直接调用其能力，按钮显示专家名 */
  selectedAgent?: SkillItem | null
  /** 选择/取消专家回调 */
  onAgentSelect?: (agent: SkillItem | null) => void
}

const ChatInputBar = forwardRef<ChatInputBarHandle, ChatInputBarProps>(function ChatInputBar(
  { onSend, value = "", onChange, isLoading, onAbort, selectedAgent = null, onAgentSelect },
  ref,
) {
  const [inputValue, setInputValue] = useState(value)
  // null=关闭；"all"=斜杠命令触发的混合面板；"agent"=专家；"skill"=技能
  const [pickerType, setPickerType] = useState<"agent" | "skill" | "all" | null>(null)
  const [pickerQuery, setPickerQuery] = useState("")
  const textareaRef = useRef<HTMLTextAreaElement>(null)

  const showPicker = pickerType !== null
  const canSend = inputValue.trim().length > 0

  const handleInput = (v: string) => {
    setInputValue(v)
    onChange?.(v)

    if (v === "/") {
      setPickerType("all")
      setPickerQuery("")
    } else if (v.startsWith("/") && showPicker) {
      setPickerQuery(v.slice(1))
    } else if (showPicker && !v.startsWith("/")) {
      setPickerType(null)
      setPickerQuery("")
    }
  }

  const handleSkillSelect = (skill: SkillItem) => {
    // 专家：直接调用对应子智能体能力，不插入文本框
    if (skill.type === "agent") {
      onAgentSelect?.(skill)
      setPickerType(null)
      setPickerQuery("")
      // 斜杠命令模式下的 /xxx 仅作搜索过滤，选中专家后清空残留
      if (inputValue.startsWith("/")) {
        setInputValue("")
        onChange?.("")
      }
      textareaRef.current?.focus()
      return
    }
    // 技能 / MCP 工具：插入中文名称到对话框
    const newText = `/${skill.name} `
    setInputValue(newText)
    onChange?.(newText)
    setPickerType(null)
    setPickerQuery("")
    textareaRef.current?.focus()
  }

  const handlePickerClose = () => {
    setPickerType(null)
    setPickerQuery("")
  }

  const togglePicker = (type: "agent" | "skill") => {
    setPickerQuery("")
    setPickerType((prev) => (prev === type ? null : type))
    textareaRef.current?.focus()
  }

  const handleSend = () => {
    if (!canSend) return
    onSend?.(inputValue.trim())
    setInputValue("")
    setPickerType(null)
    setPickerQuery("")
  }

  useEffect(() => {
    setInputValue(value)
  }, [value])

  useImperativeHandle(ref, () => ({
    focus: () => textareaRef.current?.focus(),
  }), [])

  return (
    <div className="shrink-0 bg-background/95 px-4 pb-5 pt-3 backdrop-blur-sm sm:px-6">
      <div className="relative mx-auto w-full max-w-3xl">
        {/* 技能选择面板 */}
        {showPicker && (
          <SkillPicker
            query={pickerQuery}
            filterType={pickerType === "all" ? undefined : pickerType}
            searchable={pickerType === "skill"}
            onSelect={handleSkillSelect}
            onClose={handlePickerClose}
          />
        )}

        <div className="flex flex-col gap-1 rounded-2xl border border-border/70 bg-card shadow-md shadow-black/[0.03] transition-all focus-within:border-primary/40 focus-within:shadow-lg focus-within:ring-4 focus-within:ring-primary/10">
          <textarea
            ref={textareaRef}
            rows={2}
            value={inputValue}
            onChange={(e) => handleInput(e.target.value)}
            onKeyDown={(e) => {
              if (showPicker && ["Enter", "ArrowUp", "ArrowDown", "Escape"].includes(e.key)) {
                return
              }
              if (e.key === "Enter" && !e.shiftKey && !isLoading) {
                e.preventDefault()
                handleSend()
              }
            }}
            disabled={isLoading}
            placeholder={isLoading ? "智能体正在思考中…" : "输入您的问题…"}
            className="w-full resize-none bg-transparent px-4 pt-3.5 text-sm leading-relaxed text-foreground placeholder:text-muted-foreground/50 focus:outline-none disabled:cursor-not-allowed"
          />

          <div className="flex items-center justify-between px-2.5 pb-2.5">
            {/* 左侧：召唤专家 / 选择技能 */}
            <div className="flex items-center gap-1">
              <button
                type="button"
                onClick={() => (selectedAgent ? onAgentSelect?.(null) : togglePicker("agent"))}
                className={cn(
                  "flex items-center gap-1.5 rounded-full px-2.5 py-1.5 text-xs font-medium transition-colors",
                  pickerType === "agent" || selectedAgent
                    ? "bg-primary/10 text-primary"
                    : "text-muted-foreground/60 hover:bg-muted hover:text-foreground"
                )}
              >
                <BotIcon className="size-3.5" />
                <span>{selectedAgent ? selectedAgent.name : "召唤专家"}</span>
                {selectedAgent && <XIcon className="size-3" />}
              </button>

              <button
                type="button"
                onClick={() => togglePicker("skill")}
                className={cn(
                  "flex items-center gap-1.5 rounded-full px-2.5 py-1.5 text-xs font-medium transition-colors",
                  pickerType === "skill"
                    ? "bg-primary/10 text-primary"
                    : "text-muted-foreground/60 hover:bg-muted hover:text-foreground"
                )}
              >
                <SparklesIcon className="size-3.5" />
                <span>选择技能</span>
              </button>
            </div>

            {/* 右侧：发送 / 停止按钮 */}
            {isLoading ? (
              <button
                type="button"
                onClick={onAbort}
                title="停止生成"
                className="flex size-8 items-center justify-center rounded-full border border-border/70 bg-card text-foreground shadow-sm transition-colors hover:bg-muted"
              >
                <SquareIcon className="size-3" />
              </button>
            ) : (
              <button
                type="button"
                onClick={handleSend}
                disabled={!canSend}
                title="发送"
                className={cn(
                  "flex size-8 items-center justify-center rounded-full transition-all",
                  canSend
                    ? "bg-primary text-primary-foreground shadow-sm hover:bg-primary/90"
                    : "bg-muted text-muted-foreground/50"
                )}
              >
                <SendHorizonalIcon className="size-3.5" />
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  )
})

export { ChatInputBar, type ChatInputBarHandle }

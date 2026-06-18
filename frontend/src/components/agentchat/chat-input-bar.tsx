import { useEffect, useRef, useState } from "react"
import {
  SendHorizonalIcon,
  SquareIcon,
  SparklesIcon,
  FolderIcon,
  FolderOpenIcon,
  CheckIcon,
} from "lucide-react"
import { Button } from "@/components/ui/button"
import {
  Popover,
  PopoverContent,
  PopoverTrigger,
} from "@/components/ui/popover"
import { SkillPicker } from "@/components/agentchat/skill-picker"
import {
  fetchWorkspaces,
  type SkillItem,
  type Workspace,
} from "@/api"
import { cn } from "@/lib/utils"

// ─── ChatInputBar ────────────────────────────────────────────────────────────

type ChatInputBarProps = {
  onSend?: (text: string) => void
  value?: string
  onChange?: (value: string) => void
  isLoading?: boolean
  onAbort?: () => void
  /** 当前工作空间 ID（null = 未选择） */
  workspaceId?: string | null
  /** 工作空间变更 */
  onWorkspaceChange?: (workspaceId: string | null) => void
}

function ChatInputBar({ onSend, value = "", onChange, isLoading, onAbort, workspaceId, onWorkspaceChange }: ChatInputBarProps) {
  const [inputValue, setInputValue] = useState(value)
  const [showPicker, setShowPicker] = useState(false)
  const [pickerQuery, setPickerQuery] = useState("")
  const textareaRef = useRef<HTMLTextAreaElement>(null)

  const handleInput = (v: string) => {
    setInputValue(v)
    onChange?.(v)

    if (v === "/") {
      setShowPicker(true)
      setPickerQuery("")
    } else if (v.startsWith("/") && showPicker) {
      setPickerQuery(v.slice(1))
    } else if (showPicker && !v.startsWith("/")) {
      setShowPicker(false)
      setPickerQuery("")
    }
  }

  const handleSkillSelect = (skill: SkillItem) => {
    const newText = `/${skill.id} `
    setInputValue(newText)
    onChange?.(newText)
    setShowPicker(false)
    setPickerQuery("")
    textareaRef.current?.focus()
  }

  const handlePickerClose = () => {
    setShowPicker(false)
    setPickerQuery("")
  }

  const handleSend = () => {
    if (!inputValue.trim()) return
    onSend?.(inputValue.trim())
    setInputValue("")
    setShowPicker(false)
    setPickerQuery("")
  }

  useEffect(() => {
    setInputValue(value)
  }, [value])

  return (
    <div className="relative shrink-0 border-t border-border/60 bg-background/80 px-6 py-4 backdrop-blur-sm">
      {/* 技能选择面板 */}
      {showPicker && (
        <SkillPicker
          query={pickerQuery}
          onSelect={handleSkillSelect}
          onClose={handlePickerClose}
        />
      )}

      <div className="flex flex-col gap-2 rounded-xl border border-border/70 bg-card shadow-sm transition-shadow focus-within:shadow-md focus-within:border-border">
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
          className="w-full resize-none bg-transparent px-4 pt-3 text-sm leading-relaxed text-foreground placeholder:text-muted-foreground/60 focus:outline-none disabled:cursor-not-allowed"
        />

        <div className="flex items-center justify-between px-3 pb-2.5">
          {/* 左侧：工作空间 + 技能 */}
          <div className="flex items-center gap-1">
            {/* 工作空间选择 */}
            {onWorkspaceChange && (
              <WorkspaceButton
                value={workspaceId ?? null}
                onChange={onWorkspaceChange}
              />
            )}

            {/* 技能按钮 */}
            <button
              type="button"
              onClick={() => {
                setShowPicker((prev) => !prev)
                setPickerQuery("")
              }}
              className={`flex items-center gap-1.5 rounded-md px-2 py-1 text-xs transition-colors ${
                showPicker
                  ? "bg-primary/10 text-primary"
                  : "text-muted-foreground/50 hover:text-muted-foreground hover:bg-muted/50"
              }`}
            >
              <SparklesIcon className="size-3.5" />
              <span>技能</span>
            </button>
          </div>

          {/* 右侧：发送按钮 */}
          {isLoading ? (
            <Button
              size="icon"
              variant="outline"
              onClick={onAbort}
              className="size-8 rounded-lg"
            >
              <SquareIcon className="size-3.5" />
            </Button>
          ) : (
            <Button
              size="icon"
              onClick={handleSend}
              disabled={!inputValue.trim()}
              className="size-8 rounded-lg"
            >
              <SendHorizonalIcon className="size-3.5" />
            </Button>
          )}
        </div>
      </div>
    </div>
  )
}

// ─── WorkspaceButton（只读选择，从已有工作空间中选取） ──────────

function WorkspaceButton({
  value,
  onChange,
}: {
  value: string | null
  onChange: (id: string | null) => void
}) {
  const [open, setOpen] = useState(false)
  const [workspaces, setWorkspaces] = useState<Workspace[]>([])
  const [isLoading, setIsLoading] = useState(false)
  // 立即显示的选中名称（避免依赖异步列表匹配）
  const [selectedName, setSelectedName] = useState<string | null>(null)

  const selected = workspaces.find((w) => String(w.id) === value)
  const displayName = selected?.name ?? selectedName

  const loadWorkspaces = async () => {
    setIsLoading(true)
    try {
      const list = await fetchWorkspaces()
      setWorkspaces(list)
      // 同步：如果已有外部 value 但没本地名称，从新列表中补齐
      if (value && !selectedName) {
        const found = list.find((w) => String(w.id) === value)
        if (found) setSelectedName(found.name)
      }
    } catch {
      setWorkspaces([])
    } finally {
      setIsLoading(false)
    }
  }

  useEffect(() => {
    if (open) loadWorkspaces()
  }, [open])

  useEffect(() => {
    loadWorkspaces()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  useEffect(() => {
    if (value && workspaces.length > 0 && !workspaces.find((w) => String(w.id) === value)) {
      loadWorkspaces()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [value])

  return (
    <Popover open={open} onOpenChange={setOpen}>
      <PopoverTrigger asChild>
        <button
          type="button"
          className={cn(
            "group flex items-center gap-1.5 rounded-md px-2 py-1 text-xs transition-colors",
            displayName
              ? "text-primary bg-primary/8 hover:bg-primary/12"
              : "text-muted-foreground/50 hover:bg-muted/50 hover:text-muted-foreground"
          )}
        >
          {displayName ? (
            <>
              <FolderOpenIcon className="size-3.5" />
              <span className="max-w-[100px] truncate">{displayName}</span>
            </>
          ) : (
            <>
              <FolderIcon className="size-3.5" />
              <span>工作空间</span>
            </>
          )}
        </button>
      </PopoverTrigger>

      <PopoverContent align="start" sideOffset={4} className="w-64 p-0 shadow-lg">
        {workspaces.length > 0 ? (
          <div className="max-h-48 overflow-y-auto p-1">
            <div className="px-2.5 py-1.5 text-[10px] font-medium text-muted-foreground/60 uppercase tracking-wider">
              最近
            </div>
            {workspaces.map((ws) => (
              <button
                key={ws.id}
                type="button"
                onClick={() => {
                  setSelectedName(ws.name)
                  onChange(String(ws.id))
                  setOpen(false)
                }}
                className="flex w-full items-center gap-2.5 rounded-md px-2.5 py-2 text-left transition-colors hover:bg-muted/50"
              >
                <span
                  className="flex size-6 shrink-0 items-center justify-center rounded-md text-xs"
                  style={{ backgroundColor: ws.color + "18", color: ws.color }}
                >
                  {ws.icon || "📁"}
                </span>
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm text-foreground">{ws.name}</p>
                </div>
                {String(ws.id) === value && (
                  <CheckIcon className="size-4 shrink-0 text-primary" />
                )}
              </button>
            ))}
          </div>
        ) : (
          <div className="px-2.5 py-4 text-center text-xs text-muted-foreground/50">
            {isLoading ? "加载中…" : "暂无工作空间，请在侧边栏创建"}
          </div>
        )}
      </PopoverContent>
    </Popover>
  )
}

export { ChatInputBar }

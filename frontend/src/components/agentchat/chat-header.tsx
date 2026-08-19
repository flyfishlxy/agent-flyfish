import { useEffect, useState } from "react"
import {
  EditIcon,
  BellIcon,
  Settings2Icon,
  HistoryIcon,
  MessageSquareIcon,
  Trash2Icon,
} from "lucide-react"
import { Button } from "@/components/ui/button"
import {
  Popover,
  PopoverContent,
  PopoverTrigger,
} from "@/components/ui/popover"
import { useSessionHistory } from "@/hooks/use-session-history"
import { useSessionSelect } from "@/components/layouts/app-shell"
import { deleteSession } from "@/api"
import logoIcon from "@/assets/icon/logo-flyfish.svg"

type ChatHeaderProps = {
  onNewSession?: () => void
}

function ChatHeader({ onNewSession }: ChatHeaderProps) {
  const sessionSelect = useSessionSelect()

  return (
    <header className="flex h-14 shrink-0 items-center justify-between border-b border-border/60 bg-background/80 px-6 backdrop-blur-sm">
      {/* 左侧：智能体信息 */}
      <div className="flex shrink-0 items-center gap-2.5">
        <div className="flex size-8 items-center justify-center rounded-lg bg-card shadow-sm ring-1 ring-border/60">
          <img src={logoIcon} alt="Flyfish" className="size-4.5" />
        </div>
        <div className="flex flex-col">
          <span className="text-sm font-semibold leading-tight text-foreground">Flyfish Agent</span>
          <span className="flex items-center gap-1.5 text-xs text-muted-foreground">
            <span className="inline-block size-1.5 rounded-full bg-emerald-400" />
            在线 · 智能调度中
          </span>
        </div>
      </div>

      {/* 右侧：操作按钮 */}
      <div className="flex shrink-0 items-center gap-1">
        <Button
          variant="ghost"
          size="icon"
          title="新建会话"
          onClick={onNewSession}
          className="size-8 text-muted-foreground hover:text-foreground"
        >
          <EditIcon className="size-4" />
        </Button>

        <HistorySessionsPopover onSelect={sessionSelect} />

        <Button variant="ghost" size="icon" className="relative size-8 text-muted-foreground hover:text-foreground">
          <BellIcon className="size-4" />
        </Button>
        <Button variant="ghost" size="icon" className="size-8 text-muted-foreground hover:text-foreground">
          <Settings2Icon className="size-4" />
        </Button>
      </div>
    </header>
  )
}

// ─── 历史会话 Popover（分页加载全部会话） ────────────────────────────────────

function HistorySessionsPopover({
  onSelect,
}: {
  onSelect: ((threadId: string) => void) | null
}) {
  const { sessions, isLoading, load } = useSessionHistory()
  const [open, setOpen] = useState(false)

  useEffect(() => {
    if (open) load()
  }, [open, load])

  const handleSelect = (threadId: string) => {
    onSelect?.(threadId)
    setOpen(false)
  }

  const handleDelete = async (e: React.MouseEvent, threadId: string) => {
    e.stopPropagation()
    try {
      await deleteSession(threadId)
      load()
    } catch { /* ignore */ }
  }

  return (
    <Popover open={open} onOpenChange={setOpen}>
      <PopoverTrigger asChild>
        <Button
          variant="ghost"
          size="icon"
          title="历史会话"
          className="size-8 text-muted-foreground hover:text-foreground"
        >
          <HistoryIcon className="size-4" />
        </Button>
      </PopoverTrigger>

      <PopoverContent align="end" sideOffset={8} className="w-72 p-0">
        <div className="border-b border-border/40 px-3 py-2 text-xs font-medium text-muted-foreground">
          历史会话
        </div>

        <div className="max-h-96 overflow-y-auto p-1">
          {sessions.length === 0 && !isLoading && (
            <div className="px-3 py-8 text-center text-xs text-muted-foreground/50">暂无历史会话</div>
          )}

          {sessions.map((session) => (
            <div
              key={session.threadId}
              className="group flex items-center gap-1 rounded-md px-2 py-1.5 transition-colors hover:bg-muted/50"
            >
              <button
                type="button"
                onClick={() => handleSelect(session.threadId)}
                className="flex min-w-0 flex-1 items-center gap-2 text-left"
              >
                <MessageSquareIcon className="size-3.5 shrink-0 text-muted-foreground" />
                <span className="truncate text-sm text-foreground">
                  {session.title || "未命名会话"}
                </span>
              </button>
              <button
                type="button"
                onClick={(e) => handleDelete(e, session.threadId)}
                className="flex size-6 shrink-0 items-center justify-center rounded opacity-0 transition-opacity group-hover:opacity-100 hover:bg-muted hover:text-destructive"
              >
                <Trash2Icon className="size-3.5" />
              </button>
            </div>
          ))}
        </div>
      </PopoverContent>
    </Popover>
  )
}

export { ChatHeader }

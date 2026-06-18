import {
  BotIcon,
  EditIcon,
  BellIcon,
  Settings2Icon,
} from "lucide-react"
import { Button } from "@/components/ui/button"

type ChatHeaderProps = {
  onNewSession?: () => void
}

function ChatHeader({ onNewSession }: ChatHeaderProps) {
  return (
    <header className="flex h-14 shrink-0 items-center justify-between border-b border-border/60 bg-background/80 px-6 backdrop-blur-sm">
      {/* 左侧：智能体信息 */}
      <div className="flex shrink-0 items-center gap-3">
        <div className="flex size-8 items-center justify-center rounded-lg bg-primary/8 ring-1 ring-primary/15">
          <BotIcon className="size-4 text-primary/70" />
        </div>
        <div className="flex flex-col">
          <span className="text-sm font-medium leading-tight text-foreground">Flyfish Agent</span>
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

export { ChatHeader }

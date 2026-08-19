import { CalendarDaysIcon, CodeIcon, HeartPulseIcon, MailIcon } from "lucide-react"
import logoIcon from "@/assets/icon/logo-flyfish.svg"

type Suggestion = {
  icon: typeof HeartPulseIcon
  title: string
  prompt: string
}

// 前 3 个展示主智能体职责（自带 skill / 起草创作 / 日程规划），最后 1 个展示健管子智能体
const SUGGESTIONS: Suggestion[] = [
  { icon: CodeIcon, title: "代码审查", prompt: "帮我审查最近这次代码变更" },
  { icon: MailIcon, title: "邮件起草", prompt: "帮我起草一封项目周报的邮件" },
  { icon: CalendarDaysIcon, title: "日程规划", prompt: "帮我规划本周的工作安排" },
  { icon: HeartPulseIcon, title: "健康管理方案", prompt: "帮我制定一份糖尿病的健康管理方案" },
]

function ChatWelcome({ onPick }: { onPick?: (text: string) => void }) {
  return (
    <div className="flex flex-1 flex-col items-center justify-center gap-10 px-6 py-12">
      {/* 品牌区 */}
      <div className="flex flex-col items-center gap-4 text-center">
        <div className="flex size-16 items-center justify-center rounded-2xl bg-card shadow-md ring-1 ring-border/60">
          <img src={logoIcon} alt="Flyfish" className="size-9" />
        </div>
        <div className="flex flex-col gap-1.5">
          <h2 className="text-2xl font-semibold tracking-tight text-foreground">
            您好，我是 Flyfish 智能体
          </h2>
          <p className="max-w-md text-sm leading-relaxed text-muted-foreground">
            专业的智能助手，理解需求并协调多智能体协作完成任务
          </p>
        </div>
      </div>

      {/* 快捷建议 */}
      <div className="grid w-full max-w-xl grid-cols-1 gap-3 sm:grid-cols-2">
        {SUGGESTIONS.map((item) => {
          const Icon = item.icon
          return (
            <button
              key={item.title}
              type="button"
              onClick={() => onPick?.(item.prompt)}
              className="group flex items-center gap-3 rounded-xl border border-border/70 bg-card px-4 py-3 text-left shadow-sm transition-all hover:-translate-y-0.5 hover:border-primary/30 hover:shadow-md"
            >
              <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-accent text-accent-foreground transition-colors group-hover:bg-primary/10 group-hover:text-primary">
                <Icon className="size-4" />
              </div>
              <div className="min-w-0">
                <div className="truncate text-sm font-medium text-foreground">{item.title}</div>
                <div className="truncate text-xs text-muted-foreground">{item.prompt}</div>
              </div>
            </button>
          )
        })}
      </div>
    </div>
  )
}

export { ChatWelcome }

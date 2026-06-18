import { useEffect, useRef, useState, useCallback } from "react"
import { Bot, Wrench, Sparkles, Search } from "lucide-react"
import { fetchSkills, type SkillItem } from "@/api"

type SkillPickerProps = {
  /** 输入框中 / 之后的搜索文本 */
  query: string
  /** 选中技能后的回调 */
  onSelect: (skill: SkillItem) => void
  /** 关闭面板回调 */
  onClose: () => void
}

/**
 * 技能选择面板：输入 / 后弹出，展示可用子智能体和 MCP 工具列表
 */
function SkillPicker({ query, onSelect, onClose }: SkillPickerProps) {
  const [skills, setSkills] = useState<SkillItem[]>([])
  const [loading, setLoading] = useState(true)
  const [activeIndex, setActiveIndex] = useState(0)
  const containerRef = useRef<HTMLDivElement>(null)

  // 加载技能列表
  useEffect(() => {
    let cancelled = false
    fetchSkills()
      .then((data) => {
        if (!cancelled) {
          setSkills(data)
          setLoading(false)
        }
      })
      .catch(() => {
        if (!cancelled) setLoading(false)
      })
    return () => { cancelled = true }
  }, [])

  // 按搜索文本过滤
  const filtered = skills.filter((s) => {
    if (!query) return true
    const q = query.toLowerCase()
    return (
      s.name.toLowerCase().includes(q) ||
      s.id.toLowerCase().includes(q) ||
      s.description.toLowerCase().includes(q) ||
      s.tags.some((t) => t.toLowerCase().includes(q))
    )
  })

  // 重置选中索引
  useEffect(() => {
    setActiveIndex(0)
  }, [query])

  // 键盘导航
  const handleKeyDown = useCallback(
    (e: React.KeyboardEvent) => {
      if (e.key === "ArrowDown") {
        e.preventDefault()
        setActiveIndex((i) => Math.min(i + 1, filtered.length - 1))
      } else if (e.key === "ArrowUp") {
        e.preventDefault()
        setActiveIndex((i) => Math.max(i - 1, 0))
      } else if (e.key === "Enter") {
        e.preventDefault()
        if (filtered[activeIndex]) {
          onSelect(filtered[activeIndex])
        }
      } else if (e.key === "Escape") {
        e.preventDefault()
        onClose()
      }
    },
    [filtered, activeIndex, onSelect, onClose]
  )

  // 注册全局键盘事件
  useEffect(() => {
    document.addEventListener("keydown", handleKeyDown as unknown as EventListener)
    return () => document.removeEventListener("keydown", handleKeyDown as unknown as EventListener)
  }, [handleKeyDown])

  // 滚动到活跃项
  useEffect(() => {
    const el = containerRef.current?.querySelector(`[data-index="${activeIndex}"]`)
    el?.scrollIntoView({ block: "nearest" })
  }, [activeIndex])

  // 点击外部关闭
  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        onClose()
      }
    }
    document.addEventListener("mousedown", handleClickOutside)
    return () => document.removeEventListener("mousedown", handleClickOutside)
  }, [onClose])

  return (
    <div
      ref={containerRef}
      className="absolute bottom-full left-0 right-0 mb-2 max-h-72 overflow-hidden rounded-xl border border-border/70 bg-card shadow-lg"
    >
      {/* 搜索头 */}
      <div className="flex items-center gap-2 border-b border-border/50 px-3 py-2">
        <Search className="size-3.5 text-muted-foreground" />
        <span className="text-xs text-muted-foreground">
          {query ? `搜索 "${query}"` : "搜索技能…"}
        </span>
        <span className="ml-auto text-[10px] text-muted-foreground/60">
          ↑↓ 导航 · Enter 选择 · Esc 关闭
        </span>
      </div>

      {/* 列表 */}
      <div className="overflow-y-auto max-h-60 p-1">
        {loading ? (
          <div className="px-3 py-6 text-center text-xs text-muted-foreground">加载中…</div>
        ) : filtered.length === 0 ? (
          <div className="px-3 py-6 text-center text-xs text-muted-foreground">
            {skills.length === 0 ? "暂无可用技能" : "未找到匹配的技能"}
          </div>
        ) : (
          filtered.map((skill, idx) => (
            <button
              key={skill.id}
              data-index={idx}
              className={`flex w-full items-start gap-3 rounded-lg px-3 py-2.5 text-left transition-colors ${
                idx === activeIndex
                  ? "bg-primary/8 text-foreground"
                  : "text-foreground/80 hover:bg-muted/50"
              }`}
              onClick={() => onSelect(skill)}
              onMouseEnter={() => setActiveIndex(idx)}
            >
              <div className={`mt-0.5 flex size-7 shrink-0 items-center justify-center rounded-md ${
                skill.type === "agent" ? "bg-blue-500/10" : skill.type === "skill" ? "bg-purple-500/10" : "bg-amber-500/10"
              }`}>
                {skill.type === "agent" ? (
                  <Bot className="size-3.5 text-blue-500" />
                ) : skill.type === "skill" ? (
                  <Sparkles className="size-3.5 text-purple-500" />
                ) : (
                  <Wrench className="size-3.5 text-amber-500" />
                )}
              </div>
              <div className="flex-1 min-w-0">
                <div className="flex items-center gap-2">
                  <span className="text-sm font-medium">{skill.name}</span>
                  <span className={`rounded px-1.5 py-0.5 text-[10px] font-medium ${
                    skill.type === "agent"
                      ? "bg-blue-500/10 text-blue-600"
                      : skill.type === "skill"
                      ? "bg-purple-500/10 text-purple-600"
                      : "bg-amber-500/10 text-amber-600"
                  }`}>
                    {skill.type === "agent" ? "智能体" : skill.type === "skill" ? "技能" : "工具"}
                  </span>
                </div>
                <p className="mt-0.5 text-xs text-muted-foreground line-clamp-1">
                  {skill.description}
                </p>
                {skill.tags.length > 0 && (
                  <div className="mt-1 flex flex-wrap gap-1">
                    {skill.tags.map((tag) => (
                      <span key={tag} className="rounded bg-muted/60 px-1.5 py-0.5 text-[10px] text-muted-foreground">
                        {tag}
                      </span>
                    ))}
                  </div>
                )}
              </div>
            </button>
          ))
        )}
      </div>
    </div>
  )
}

export { SkillPicker }
export type { SkillItem }

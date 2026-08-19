import { useEffect, useRef, useState, useCallback, useMemo } from "react"
import { Bot, Wrench, Sparkles, Search, X } from "lucide-react"
import { fetchSkills, type SkillItem } from "@/api"

type SkillPickerProps = {
  /** 斜杠命令模式下，跟随输入框 / 之后的外部搜索词 */
  query?: string
  /** 按类型过滤（agent=专家 / skill=技能 / mcp=工具），不传则展示全部 */
  filterType?: "agent" | "skill" | "mcp"
  /** 是否渲染内部搜索框（按钮模式为 true，专家面板无需搜索） */
  searchable?: boolean
  /** 选中技能后的回调 */
  onSelect: (skill: SkillItem) => void
  /** 关闭面板回调 */
  onClose: () => void
}

const TYPE_META: Record<string, { label: string; icon: typeof Bot; iconClass: string }> = {
  agent: { label: "专家", icon: Bot, iconClass: "bg-blue-500/10 text-blue-600 ring-blue-500/20" },
  skill: { label: "技能", icon: Sparkles, iconClass: "bg-violet-500/10 text-violet-600 ring-violet-500/20" },
  mcp: { label: "工具", icon: Wrench, iconClass: "bg-amber-500/10 text-amber-600 ring-amber-500/20" },
}

const PANEL_TITLE: Record<string, string> = {
  agent: "召唤专家",
  skill: "选择技能",
  mcp: "选择工具",
}

/**
 * 技能选择面板（命令面板风格）：展示专家（子智能体）、技能和 MCP 工具。
 * - 按钮模式（searchable=true）：顶部真实搜索框
 * - 斜杠模式：跟随输入框 query 过滤，无搜索框
 */
function SkillPicker({ query, filterType, searchable, onSelect, onClose }: SkillPickerProps) {
  const [skills, setSkills] = useState<SkillItem[]>([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState("")
  const [activeIndex, setActiveIndex] = useState(0)
  const containerRef = useRef<HTMLDivElement>(null)
  const searchInputRef = useRef<HTMLInputElement>(null)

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

  // 聚焦搜索框
  useEffect(() => {
    if (searchable) searchInputRef.current?.focus()
  }, [searchable])

  // 当前生效的关键词：按钮模式用内部 search，斜杠模式用外部 query
  const keyword = searchable ? search : (query ?? "")

  // 按类型 + 关键词过滤
  const filtered = useMemo(() => {
    return skills.filter((s) => {
      if (filterType && s.type !== filterType) return false
      if (!keyword) return true
      const q = keyword.toLowerCase()
      return (
        s.name.toLowerCase().includes(q) ||
        s.id.toLowerCase().includes(q) ||
        s.description.toLowerCase().includes(q) ||
        s.tags.some((t) => t.toLowerCase().includes(q))
      )
    })
  }, [skills, filterType, keyword])

  // 重置选中索引
  useEffect(() => {
    setActiveIndex(0)
  }, [keyword, filterType])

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
        if (filtered[activeIndex]) onSelect(filtered[activeIndex])
      } else if (e.key === "Escape") {
        e.preventDefault()
        onClose()
      }
    },
    [filtered, activeIndex, onSelect, onClose]
  )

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
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) onClose()
    }
    document.addEventListener("mousedown", handleClickOutside)
    return () => document.removeEventListener("mousedown", handleClickOutside)
  }, [onClose])

  const title = filterType ? PANEL_TITLE[filterType] : "全部"
  const isMixed = filterType === undefined

  const emptyText = loading
    ? "加载中…"
    : filtered.length === 0
      ? (filterType === "agent" ? "暂无可用专家" : filterType === "skill" ? "未找到匹配的技能" : "暂无可用项")
      : ""

  return (
    <div
      ref={containerRef}
      className="absolute bottom-full left-0 mb-2 w-80 overflow-hidden rounded-xl border border-border/60 bg-card shadow-xl"
    >
      {/* 搜索框（仅按钮模式） */}
      {searchable && (
        <div className="flex items-center gap-2 border-b border-border/50 px-3 py-2.5">
          <Search className="size-4 shrink-0 text-muted-foreground/70" />
          <input
            ref={searchInputRef}
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="搜索技能…"
            className="w-full bg-transparent text-sm text-foreground placeholder:text-muted-foreground/50 focus:outline-none"
          />
          {search && (
            <button
              type="button"
              onClick={() => setSearch("")}
              className="flex size-5 shrink-0 items-center justify-center rounded-md text-muted-foreground/60 transition-colors hover:bg-muted hover:text-foreground"
            >
              <X className="size-3.5" />
            </button>
          )}
        </div>
      )}

      {/* 列表区 */}
      <div className="max-h-72 overflow-y-auto p-1.5">
        {emptyText ? (
          <div className="flex flex-col items-center justify-center gap-2 px-3 py-10 text-center">
            <Search className="size-5 text-muted-foreground/30" />
            <span className="text-xs text-muted-foreground/60">{emptyText}</span>
          </div>
        ) : (
          <>
            {/* 分组标题 + 数量 */}
            <div className="px-2.5 pb-1 pt-1.5 text-[11px] font-medium tracking-wide text-muted-foreground/60">
              {title} · {filtered.length}
            </div>

            {filtered.map((skill, idx) => {
              const meta = TYPE_META[skill.type] ?? TYPE_META.mcp
              const Icon = meta.icon
              const active = idx === activeIndex
              return (
                <button
                  key={skill.id}
                  data-index={idx}
                  onClick={() => onSelect(skill)}
                  onMouseEnter={() => setActiveIndex(idx)}
                  className={`flex w-full items-center gap-2.5 rounded-lg px-2.5 py-2 text-left transition-colors ${
                    active ? "bg-muted" : ""
                  }`}
                >
                  <div className={`flex size-7 shrink-0 items-center justify-center rounded-md ring-1 ${meta.iconClass}`}>
                    <Icon className="size-3.5" />
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-baseline gap-1.5">
                      <span className="truncate text-[13px] font-medium text-foreground">{skill.name}</span>
                      {isMixed && (
                        <span className="shrink-0 text-[10px] text-muted-foreground/60">{meta.label}</span>
                      )}
                    </div>
                    <div className="truncate text-xs text-muted-foreground">{skill.description}</div>
                  </div>
                </button>
              )
            })}
          </>
        )}
      </div>
    </div>
  )
}

export { SkillPicker }
export type { SkillItem }

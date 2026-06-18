import { useEffect, useState } from "react"
import { Bot, Wrench, Sparkles, ChevronRight, Search, ArrowLeft } from "lucide-react"
import { AppShell } from "@/components/layouts/app-shell"
import { fetchToolList, fetchToolDetail, type ToolDetail, type ToolListResult } from "@/api"

const TYPE_ICON: Record<string, React.ElementType> = {
  agent: Bot,
  mcp: Wrench,
  skill: Sparkles,
}

const TYPE_LABEL: Record<string, string> = {
  agent: "子智能体",
  mcp: "MCP 工具",
  skill: "自定义技能",
}

const TYPE_COLORS: Record<string, { bg: string; text: string; border: string; dot: string }> = {
  agent: { bg: "bg-blue-50", text: "text-blue-600", border: "border-blue-200", dot: "bg-blue-500" },
  mcp: { bg: "bg-amber-50", text: "text-amber-600", border: "border-amber-200", dot: "bg-amber-500" },
  skill: { bg: "bg-purple-50", text: "text-purple-600", border: "border-purple-200", dot: "bg-purple-500" },
}

function ToolsPage() {
  const [data, setData] = useState<ToolListResult | null>(null)
  const [loading, setLoading] = useState(true)
  const [activeCategory, setActiveCategory] = useState<string | null>(null)
  const [searchQuery, setSearchQuery] = useState("")
  const [selectedTool, setSelectedTool] = useState<ToolDetail | null>(null)
  const [detailLoading, setDetailLoading] = useState(false)

  useEffect(() => {
    fetchToolList()
      .then((d) => setData(d))
      .catch(() => {})
      .finally(() => setLoading(false))
  }, [])

  const filteredTools = data?.tools.filter((tool) => {
    if (activeCategory && tool.type !== activeCategory) return false
    if (!searchQuery) return true
    const q = searchQuery.toLowerCase()
    return (
      tool.name.toLowerCase().includes(q) ||
      tool.description.toLowerCase().includes(q) ||
      tool.source.toLowerCase().includes(q)
    )
  })

  const handleToolClick = async (tool: ToolDetail) => {
    setSelectedTool(tool)
    if (tool.content) return
    setDetailLoading(true)
    try {
      const detail = await fetchToolDetail(tool.type, tool.id)
      setSelectedTool(detail)
    } catch {
      // 保留列表中的基本信息
    } finally {
      setDetailLoading(false)
    }
  }

  return (
    <AppShell>
      <div className="flex h-full flex-col overflow-hidden">
        {/* Header */}
        <div className="shrink-0 border-b border-border/60 bg-white px-8 py-6">
          <h1 className="text-2xl font-bold tracking-tight text-foreground">工具</h1>
          <p className="mt-1 text-sm text-muted-foreground">
            管理子智能体、MCP 工具和自定义技能
          </p>
        </div>

        {/* Body */}
        <div className="flex flex-1 overflow-hidden">
          {/* Left: List */}
          <div className="flex w-[420px] shrink-0 flex-col border-r border-border/40">
            {/* Search */}
            <div className="shrink-0 px-5 pt-5 pb-3">
              <div className="flex items-center gap-2 rounded-lg border border-border/70 bg-card px-3 py-2">
                <Search className="size-4 text-muted-foreground" />
                <input
                  type="text"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder="搜索工具…"
                  className="w-full bg-transparent text-sm outline-none placeholder:text-muted-foreground/50"
                />
              </div>
            </div>

            {/* Category Tabs */}
            <div className="shrink-0 flex gap-1 px-5 pb-3">
              <button
                onClick={() => setActiveCategory(null)}
                className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors ${
                  activeCategory === null
                    ? "bg-foreground/8 text-foreground"
                    : "text-muted-foreground hover:bg-muted/50"
                }`}
              >
                全部
              </button>
              {data?.categories.map((cat) => {
                const Icon = TYPE_ICON[cat.key] || Wrench
                return (
                  <button
                    key={cat.key}
                    onClick={() => setActiveCategory(activeCategory === cat.key ? null : cat.key)}
                    className={`flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium transition-colors ${
                      activeCategory === cat.key
                        ? "bg-foreground/8 text-foreground"
                        : "text-muted-foreground hover:bg-muted/50"
                    }`}
                  >
                    <Icon className="size-3" />
                    {cat.label}
                    <span className="text-muted-foreground/60">{cat.count}</span>
                  </button>
                )
              })}
            </div>

            {/* Tool List */}
            <div className="flex-1 overflow-y-auto px-3 pb-4">
              {loading ? (
                <div className="flex items-center justify-center py-20 text-sm text-muted-foreground">
                  加载中…
                </div>
              ) : filteredTools?.length === 0 ? (
                <div className="flex items-center justify-center py-20 text-sm text-muted-foreground">
                  {searchQuery ? "未找到匹配的工具" : "暂无工具"}
                </div>
              ) : (
                <div className="flex flex-col gap-1">
                  {filteredTools?.map((tool) => {
                    const colors = TYPE_COLORS[tool.type] || TYPE_COLORS.mcp
                    const Icon = TYPE_ICON[tool.type] || Wrench
                    const isSelected = selectedTool?.id === tool.id && selectedTool?.type === tool.type
                    return (
                      <button
                        key={`${tool.type}-${tool.id}`}
                        onClick={() => handleToolClick(tool)}
                        className={`flex items-start gap-3 rounded-lg px-3 py-3 text-left transition-colors ${
                          isSelected ? "bg-primary/6" : "hover:bg-muted/40"
                        }`}
                      >
                        <div
                          className={`mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-lg ${colors.bg}`}
                        >
                          <Icon className={`size-4 ${colors.text}`} />
                        </div>
                        <div className="min-w-0 flex-1">
                          <div className="flex items-center gap-2">
                            <span className="truncate text-sm font-medium text-foreground">{tool.name}</span>
                            <span
                              className={`shrink-0 rounded px-1.5 py-0.5 text-[10px] font-medium ${colors.bg} ${colors.text}`}
                            >
                              {TYPE_LABEL[tool.type] || tool.type}
                            </span>
                          </div>
                          <p className="mt-0.5 truncate text-xs text-muted-foreground">{tool.description}</p>
                          <div className="mt-1 flex items-center gap-1.5">
                            <span className={`size-1.5 rounded-full ${colors.dot}`} />
                            <span className="text-[10px] text-muted-foreground/60">{tool.source}</span>
                          </div>
                        </div>
                        <ChevronRight className="mt-2 size-4 text-muted-foreground/40" />
                      </button>
                    )
                  })}
                </div>
              )}
            </div>
          </div>

          {/* Right: Detail */}
          <div className="flex-1 overflow-y-auto">
            {selectedTool ? (
              <ToolDetailPanel
                tool={selectedTool}
                loading={detailLoading}
                onBack={() => setSelectedTool(null)}
              />
            ) : (
              <div className="flex h-full items-center justify-center">
                <div className="flex flex-col items-center gap-3 text-muted-foreground/50">
                  <Wrench className="size-10" />
                  <p className="text-sm">选择左侧工具查看详情</p>
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
    </AppShell>
  )
}

function ToolDetailPanel({
  tool,
  loading,
  onBack,
}: {
  tool: ToolDetail
  loading: boolean
  onBack: () => void
}) {
  const colors = TYPE_COLORS[tool.type] || TYPE_COLORS.mcp
  const Icon = TYPE_ICON[tool.type] || Wrench

  return (
    <div className="px-8 py-8">
      {/* Back */}
      <button
        onClick={onBack}
        className="mb-6 flex items-center gap-1 text-xs text-muted-foreground hover:text-foreground transition-colors"
      >
        <ArrowLeft className="size-3" />
        返回列表
      </button>

      {/* Header */}
      <div className="flex items-start gap-4">
        <div className={`flex size-14 shrink-0 items-center justify-center rounded-2xl ${colors.bg}`}>
          <Icon className={`size-6 ${colors.text}`} />
        </div>
        <div className="min-w-0 flex-1">
          <div className="flex items-center gap-3">
            <h2 className="text-xl font-bold text-foreground">{tool.name}</h2>
            <span
              className={`rounded-md px-2 py-0.5 text-xs font-medium ${colors.bg} ${colors.text} ${colors.border} border`}
            >
              {TYPE_LABEL[tool.type] || tool.type}
            </span>
          </div>
          <p className="mt-2 text-sm leading-relaxed text-muted-foreground">{tool.description}</p>
        </div>
      </div>

      {/* Meta */}
      <div className="mt-8 grid grid-cols-3 gap-4">
        <MetaCard label="来源" value={tool.source} />
        <MetaCard label="状态" value={tool.enabled ? "已启用" : "已禁用"} active={tool.enabled} />
        <MetaCard
          label="标签"
          value={tool.tags.length > 0 ? tool.tags.join(", ") : "—"
          }
        />
      </div>

      {/* Content */}
      {tool.content && (
        <div className="mt-8">
          <h3 className="mb-3 text-sm font-semibold text-foreground">技能内容</h3>
          <div className="rounded-xl border border-border/50 bg-muted/20 p-5">
            <pre className="whitespace-pre-wrap text-xs leading-relaxed text-foreground/80 font-mono">
              {tool.content}
            </pre>
          </div>
        </div>
      )}

      {loading && (
        <div className="mt-8 text-center text-sm text-muted-foreground">加载详情…</div>
      )}
    </div>
  )
}

function MetaCard({ label, value, active }: { label: string; value: string; active?: boolean }) {
  return (
    <div className="rounded-xl border border-border/40 bg-card p-4">
      <div className="text-xs text-muted-foreground">{label}</div>
      <div className={`mt-1 text-sm font-medium ${active === true ? "text-green-600" : active === false ? "text-red-500" : "text-foreground"}`}>
        {value}
      </div>
    </div>
  )
}

export { ToolsPage }

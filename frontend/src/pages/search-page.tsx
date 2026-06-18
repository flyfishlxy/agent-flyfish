import { useState, useCallback, useEffect } from "react"
import {
  SearchIcon,
  MessageSquareIcon,
  ArrowRightIcon,
  LoaderCircleIcon,
  ClockIcon,
} from "lucide-react"
import { AppShell } from "@/components/layouts/app-shell"
import { globalSearch, fetchSessions, type SearchConversation } from "@/api"
import { useNavigate, useSearchParams } from "react-router"
import { ROUTE_PATHS } from "@/constants/routes"

function SearchPage() {
  const [keyword, setKeyword] = useState("")
  const [conversations, setConversations] = useState<SearchConversation[]>([])
  const [isLoading, setIsLoading] = useState(false)
  const navigate = useNavigate()
  const [, setSearchParams] = useSearchParams()

  // 加载最近对话列表
  const loadRecent = useCallback(async () => {
    setIsLoading(true)
    try {
      // 先尝试搜索 API 获取最近对话（type=conversation 不传关键词）
      const res = await fetchSessions({ pageNumber: 1, pageSize: 50 })
      const items: SearchConversation[] = (res.results ?? []).map((s) => ({
        id: s.id,
        userId: s.userId,
        agentCode: null,
        title: s.title,
        threadId: s.threadId,
        status: "",
        lastMessageAt: s.lastActiveTime,
        messageCount: 0,
        workspaceId: s.workspaceId,
        gmtCreated: s.gmtCreated,
      }))
      setConversations(items)
    } catch {
      setConversations([])
    } finally {
      setIsLoading(false)
    }
  }, [])

  useEffect(() => {
    loadRecent()
  }, [loadRecent])

  const handleSearch = useCallback(async () => {
    if (!keyword.trim()) {
      loadRecent()
      return
    }
    setIsLoading(true)
    try {
      const res = await globalSearch(keyword.trim(), "conversation")
      setConversations(res.conversations ?? [])
    } catch {
      setConversations([])
    } finally {
      setIsLoading(false)
    }
  }, [keyword, loadRecent])

  const handleKeyDown = useCallback(
    (e: React.KeyboardEvent) => {
      if (e.key === "Enter") handleSearch()
    },
    [handleSearch],
  )

  /** 点击对话 → 导航到聊天页并加载历史（带工作空间） */
  const handleConversationClick = (threadId: string, workspaceId?: string | null) => {
    setSearchParams({})
    let url = `${ROUTE_PATHS.newChat}?threadId=${threadId}`
    if (workspaceId) url += `&workspaceId=${workspaceId}`
    navigate(url, { replace: true })
  }

  return (
    <AppShell>
      <div className="flex h-full flex-col bg-background">
        {/* 搜索头部 */}
        <div className="shrink-0 border-b border-border/60 bg-background/80 px-8 py-6 backdrop-blur-sm">
          <div className="mb-2 flex items-center gap-2">
            <h1 className="text-lg font-medium text-foreground">搜索</h1>
            {!keyword && (
              <span className="flex items-center gap-1 text-xs text-muted-foreground/60">
                <ClockIcon className="size-3" />
                最近对话
              </span>
            )}
          </div>
          <div className="flex gap-3">
            <div className="relative flex-1">
              <SearchIcon className="absolute left-3.5 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
              <input
                type="text"
                value={keyword}
                onChange={(e) => setKeyword(e.target.value)}
                onKeyDown={handleKeyDown}
                placeholder="搜索对话..."
                className="h-10 w-full rounded-lg border border-border/60 bg-muted/30 pl-10 pr-4 text-sm text-foreground placeholder:text-muted-foreground focus:border-primary/40 focus:outline-none focus:ring-2 focus:ring-primary/10"
              />
            </div>
            <button
              onClick={handleSearch}
              disabled={isLoading || !keyword.trim()}
              className="flex h-10 items-center gap-2 rounded-lg bg-primary px-5 text-sm font-medium text-primary-foreground transition-colors hover:bg-primary/90 disabled:opacity-50"
            >
              {isLoading ? <LoaderCircleIcon className="size-4 animate-spin" /> : <SearchIcon className="size-4" />}
              搜索
            </button>
          </div>
        </div>

        {/* 对话列表 */}
        <div className="flex-1 overflow-y-auto px-8 py-6">
          {isLoading && conversations.length === 0 && (
            <div className="flex h-full items-center justify-center">
              <LoaderCircleIcon className="size-8 animate-spin text-muted-foreground/40" />
            </div>
          )}

          {!isLoading && conversations.length === 0 && (
            <div className="flex h-full items-center justify-center">
              <div className="flex flex-col items-center gap-4 text-muted-foreground">
                <MessageSquareIcon className="size-12 opacity-20" />
                <p className="text-sm">{keyword ? "未找到相关对话" : "暂无最近对话"}</p>
              </div>
            </div>
          )}

          {conversations.length > 0 && (
            <section>
              <div className="mb-3 flex items-center gap-2">
                <MessageSquareIcon className="size-4 text-muted-foreground" />
                <h2 className="text-sm font-medium text-foreground">对话</h2>
                <span className="rounded-full bg-muted px-2 py-0.5 text-xs text-muted-foreground">{conversations.length}</span>
              </div>
              <div className="space-y-2">
                {conversations.map((conv) => (
                  <ConversationCard
                    key={conv.id}
                    conversation={conv}
                    onClick={() => handleConversationClick(conv.threadId, conv.workspaceId)}
                  />
                ))}
              </div>
            </section>
          )}
        </div>
      </div>
    </AppShell>
  )
}

function ConversationCard({
  conversation,
  onClick,
}: {
  conversation: SearchConversation
  onClick: () => void
}) {
  return (
    <button
      onClick={onClick}
      className="flex w-full items-center gap-3 rounded-xl border border-border/40 bg-card px-4 py-3 text-left transition-colors hover:bg-muted/50"
    >
      <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-blue-50 text-blue-500">
        <MessageSquareIcon className="size-4" />
      </div>
      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-medium text-foreground">
          {conversation.title || "未命名会话"}
        </p>
        <p className="mt-0.5 text-xs text-muted-foreground">
          {formatTime(conversation.lastMessageAt || conversation.gmtCreated)}
        </p>
      </div>
      <ArrowRightIcon className="size-4 shrink-0 text-muted-foreground/40" />
    </button>
  )
}

function formatTime(iso: string): string {
  if (!iso) return ""
  try {
    const d = new Date(iso)
    const now = new Date()
    const diffMs = now.getTime() - d.getTime()
    const diffMin = Math.floor(diffMs / 60000)

    if (diffMin < 1) return "刚刚"
    if (diffMin < 60) return `${diffMin} 分钟前`

    const diffHour = Math.floor(diffMin / 60)
    if (diffHour < 24) return `${diffHour} 小时前`

    return d.toLocaleDateString("zh-CN", { month: "short", day: "numeric" })
  } catch {
    return ""
  }
}

export { SearchPage }

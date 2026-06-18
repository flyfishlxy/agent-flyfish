import { useState, useCallback, useRef } from "react"
import { fetchSessions, type SessionItem } from "@/api"

const PAGE_SIZE = 50

export interface UseSessionHistoryReturn {
  sessions: SessionItem[]
  isLoading: boolean
  hasMore: boolean
  /** 首次加载（或重置后重新加载） */
  load: (workspaceId?: string | null) => Promise<void>
  /** 加载下一页（滚动到底部时调用） */
  loadMore: (workspaceId?: string | null) => Promise<void>
}

/**
 * 历史会话无限滚动分页 hook。
 *
 * 使用方式：
 *   const { sessions, isLoading, hasMore, load, loadMore } = useSessionHistory()
 *   useEffect(() => { load() }, [load])
 */
export function useSessionHistory(): UseSessionHistoryReturn {
  const [sessions, setSessions] = useState<SessionItem[]>([])
  const [isLoading, setIsLoading] = useState(false)
  const [hasMore, setHasMore] = useState(true)

  const pageRef = useRef(1)
  const isLoadingRef = useRef(false)
  const workspaceRef = useRef<string | null>(null)

  const fetchPage = useCallback(async (page: number, replace: boolean, workspaceId?: string | null) => {
    if (isLoadingRef.current) return
    isLoadingRef.current = true
    setIsLoading(true)

    try {
      const result = await fetchSessions({
        pageNumber: page,
        pageSize: PAGE_SIZE,
        workspaceId: workspaceId ?? null,
      })

      setSessions((prev) => (replace ? result.results : [...prev, ...result.results]))
      setHasMore(page < result.totalPages)
      pageRef.current = page
    } finally {
      isLoadingRef.current = false
      setIsLoading(false)
    }
  }, [])

  const load = useCallback(async (workspaceId?: string | null) => {
    workspaceRef.current = workspaceId ?? null
    setSessions([])
    setHasMore(true)
    pageRef.current = 1
    await fetchPage(1, true, workspaceId)
  }, [fetchPage])

  const loadMore = useCallback(async (workspaceId?: string | null) => {
    if (!hasMore || isLoadingRef.current) return
    const ws = workspaceId !== undefined ? workspaceId : workspaceRef.current
    await fetchPage(pageRef.current + 1, false, ws)
  }, [hasMore, fetchPage])

  return { sessions, isLoading, hasMore, load, loadMore }
}

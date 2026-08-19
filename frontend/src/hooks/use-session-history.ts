import { useState, useCallback } from "react"
import { fetchSessions, type SessionItem } from "@/api"

const PAGE_SIZE = 7

export interface UseSessionHistoryReturn {
  sessions: SessionItem[]
  isLoading: boolean
  /** 重新加载最近会话 */
  load: () => Promise<void>
}

/**
 * 历史会话 hook：只取最近 PAGE_SIZE 条（不分页）。
 */
export function useSessionHistory(): UseSessionHistoryReturn {
  const [sessions, setSessions] = useState<SessionItem[]>([])
  const [isLoading, setIsLoading] = useState(false)

  const load = useCallback(async () => {
    setIsLoading(true)
    try {
      const result = await fetchSessions({ pageNumber: 1, pageSize: PAGE_SIZE })
      setSessions(result.results ?? [])
    } finally {
      setIsLoading(false)
    }
  }, [])

  return { sessions, isLoading, load }
}

import { get } from "../request"

// ─── 类型定义 ─────────────────────────────────────────────────────────────────

export interface SearchResult {
  conversations: SearchConversation[]
}

export interface SearchConversation {
  id: string
  userId: string
  agentCode: string | null
  title: string | null
  threadId: string
  status: string
  lastMessageAt: string | null
  messageCount: number
  gmtCreated: string
}

// ─── API ──────────────────────────────────────────────────────────────────────

export async function globalSearch(keyword: string, type: string = "all"): Promise<SearchResult> {
  return get<SearchResult>("/api/ai/search", { keyword, type })
}

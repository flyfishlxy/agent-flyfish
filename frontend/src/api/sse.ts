import { fetchEventSource } from "@microsoft/fetch-event-source"
import { getUserId } from "@/lib/oauth/user-store"

// ─── 常量 ────────────────────────────────────────────────────────

const TOKEN_KEY = "agent_flyfish_token"

/** 构造 SSE 请求所需的认证 + 用户 ID header */
function buildAuthHeaders(): Record<string, string> {
  const headers: Record<string, string> = {}
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    headers["Authorization"] = `Bearer ${token}`
  }
  const userId = getUserId()
  if (userId) {
    headers["X-User-Id"] = userId
  }
  return headers
}

export interface SsePostJsonOptions<TRequest, TEvent> {
  data?: TRequest
  signal?: AbortSignal
  headers?: Record<string, string>
  onMessage: (event: TEvent) => void
  onError?: (error: unknown) => void
}

/**
 * POST JSON 请求并以 SSE 方式接收 JSON 事件。
 */
export async function ssePostJson<TEvent, TRequest = unknown>(
  url: string,
  options: SsePostJsonOptions<TRequest, TEvent>
): Promise<void> {
  const { data, signal, headers, onMessage, onError } = options

  await fetchEventSource(url, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Accept: "text/event-stream",
      ...buildAuthHeaders(),
      ...headers,
    },
    body: data === undefined ? undefined : JSON.stringify(data),
    signal,
    openWhenHidden: true,

    onopen: async (response) => {
      if (!response.ok) {
        throw new Error(`HTTP ${response.status}: ${response.statusText}`)
      }
    },

    onmessage: (event) => {
      if (!event.data || event.data === "[DONE]") return

      try {
        onMessage(JSON.parse(event.data) as TEvent)
      } catch {
        // 忽略非 JSON 数据行，兼容服务端心跳或代理插入内容。
      }
    },

    onerror: (error) => {
      onError?.(error)
      throw error
    },
  })
}

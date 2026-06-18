import { get } from "../request"

// ─── 类型定义 ─────────────────────────────────────────────────────────────────

export interface ToolCategory {
  key: string
  label: string
  description: string
  icon: string
  count: number
}

export interface ToolDetail {
  id: string
  name: string
  description: string
  type: "agent" | "mcp" | "skill" | string
  icon: string
  source: string
  tags: string[]
  enabled: boolean
  content: string
}

export interface ToolListResult {
  categories: ToolCategory[]
  tools: ToolDetail[]
}

// ─── API ──────────────────────────────────────────────────────────────────────

/**
 * 查询工具分类及全部工具列表
 */
export async function fetchToolList(): Promise<ToolListResult> {
  return get<ToolListResult>("/api/ai/tools/list")
}

/**
 * 查询单个工具/技能详情
 */
export async function fetchToolDetail(type: string, id: string): Promise<ToolDetail> {
  return get<ToolDetail>(`/api/ai/tools/${type}/${encodeURIComponent(id)}`)
}

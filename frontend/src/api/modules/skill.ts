import { get } from "../request"

// ─── 类型定义 ─────────────────────────────────────────────────────────────────

/** 技能项（子智能体或 MCP 工具） */
export interface SkillItem {
  /** 技能唯一标识（子智能体为 toolName，MCP 工具为工具名） */
  id: string
  /** 展示名称 */
  name: string
  /** 描述 */
  description: string
  /** 类型：agent=子智能体 / mcp=MCP工具 */
  type: "agent" | "mcp" | string
  /** lucide 图标名称 */
  icon: string
  /** 标签列表 */
  tags: string[]
  /** 推荐提问示例 */
  prompt: string
}

// ─── API ──────────────────────────────────────────────────────────────────────

/**
 * 查询可用技能列表
 */
export async function fetchSkills(): Promise<SkillItem[]> {
  return get<SkillItem[]>("/api/ai/agui/skills")
}

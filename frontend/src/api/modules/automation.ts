import { get, post, put, del, patch } from "../request"

// ─── 类型定义 ─────────────────────────────────────────────────────────────────

export interface AutomationTask {
  id: string
  userId?: string
  name: string
  description: string
  /** standalone=独立自动化 / conversation=对话自动化 */
  type: "standalone" | "conversation" | string
  /** cron 表达式 */
  schedule: string
  /** 调度描述 */
  scheduleLabel: string
  /** 任务提示词 */
  prompt: string
  /** active / paused */
  status: "active" | "paused" | string
  totalRuns: number
  successRuns: number
  failedRuns: number
  lastRunAt: string | null
  createdAt: string
  updatedAt: string
  /** 下次执行时间（运行时计算） */
  nextRunAt?: string | null
}

export interface AutomationRun {
  id: string
  taskId: string
  /** running / completed / failed */
  status: "running" | "completed" | "failed" | string
  /** 完整智能体回复（Markdown） */
  output: string | null
  /** 执行摘要 */
  result: string | null
  /** 失败错误信息 */
  error: string | null
  /** manual / scheduled */
  triggerType: "manual" | "scheduled" | string
  threadId: string | null
  agentId: string | null
  startedAt: string
  completedAt: string | null
  /** 耗时（毫秒） */
  durationMs: number | null
}

export interface AutomationRunPage {
  items: AutomationRun[]
  total: number
  page: number
  size: number
}

export interface AutomationRunStats {
  total: number
  success: number
  failed: number
  avgDurationMs: number
  successRate: number
  recent: AutomationRun[]
}

export interface CreateAutomationRequest {
  name: string
  description?: string
  type?: string
  schedule?: string
  scheduleLabel?: string
  prompt: string
}

export interface UpdateAutomationRequest {
  name?: string
  description?: string
  type?: string
  schedule?: string
  scheduleLabel?: string
  prompt?: string
  status?: string
}

// ─── API ──────────────────────────────────────────────────────────────────────

export async function fetchAutomations(): Promise<AutomationTask[]> {
  return get<AutomationTask[]>("/api/ai/automations/list")
}

export async function fetchAutomationDetail(id: string): Promise<AutomationTask> {
  return get<AutomationTask>(`/api/ai/automations/${id}`)
}

export async function createAutomation(data: CreateAutomationRequest): Promise<AutomationTask> {
  return post<AutomationTask>("/api/ai/automations/create", data as unknown as Record<string, unknown>)
}

export async function updateAutomation(id: string, data: UpdateAutomationRequest): Promise<AutomationTask> {
  return put<AutomationTask>(`/api/ai/automations/${id}`, data as unknown as Record<string, unknown>)
}

export async function deleteAutomation(id: string): Promise<void> {
  return del<void>(`/api/ai/automations/${id}`)
}

export async function toggleAutomation(id: string): Promise<AutomationTask> {
  return patch<AutomationTask>(`/api/ai/automations/${id}/toggle`)
}

export async function triggerAutomationRun(id: string): Promise<AutomationRun> {
  return post<AutomationRun>(`/api/ai/automations/${id}/run`)
}

export async function fetchAutomationRuns(
  id: string,
  params?: { status?: string; page?: number; size?: number },
): Promise<AutomationRunPage> {
  return get<AutomationRunPage>(`/api/ai/automations/${id}/runs`, params as Record<string, unknown>)
}

export async function fetchAutomationRunDetail(taskId: string, runId: string): Promise<AutomationRun> {
  return get<AutomationRun>(`/api/ai/automations/${taskId}/runs/${runId}`)
}

export async function deleteAutomationRun(taskId: string, runId: string): Promise<void> {
  return del<void>(`/api/ai/automations/${taskId}/runs/${runId}`)
}

export async function fetchAutomationRunStats(id: string): Promise<AutomationRunStats> {
  return get<AutomationRunStats>(`/api/ai/automations/${id}/stats`)
}

export async function fetchActiveRuns(): Promise<AutomationRun[]> {
  return get<AutomationRun[]>("/api/ai/automations/runs/active")
}

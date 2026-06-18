import { get, post, put, del } from "../request"

// ─── 类型定义 ─────────────────────────────────────────────────────────────────

export interface Workspace {
  id: string
  userId: string
  name: string
  path: string
  icon: string
  color: string
  description: string
  sortOrder: number
  gmtCreated: string
  gmtModified: string
}

export interface CreateWorkspaceRequest extends Record<string, unknown> {
  name: string
  path?: string
  icon?: string
  color?: string
  description?: string
}

export interface UpdateWorkspaceRequest extends Record<string, unknown> {
  name?: string
  path?: string
  icon?: string
  color?: string
  description?: string
  sortOrder?: number
}

// ─── API ──────────────────────────────────────────────────────────────────────

export async function fetchWorkspaces(): Promise<Workspace[]> {
  return get<Workspace[]>("/api/ai/workspaces/list")
}

export async function fetchWorkspace(id: string): Promise<Workspace> {
  return get<Workspace>(`/api/ai/workspaces/${id}`)
}

export async function createWorkspace(data: CreateWorkspaceRequest): Promise<Workspace> {
  return post<Workspace>("/api/ai/workspaces/create", data)
}

export async function updateWorkspace(id: string, data: UpdateWorkspaceRequest): Promise<Workspace> {
  return put<Workspace>(`/api/ai/workspaces/${id}`, data)
}

export async function deleteWorkspace(id: string): Promise<void> {
  del<void>(`/api/ai/workspaces/${id}`)
}

/** 将当前用户无归属的会话迁移到指定工作空间 */
export async function migrateOrphanConversations(workspaceId: string): Promise<{ affected: number }> {
  return post<{ affected: number }>(`/api/ai/workspaces/${workspaceId}/migrate-orphan-conversations`)
}

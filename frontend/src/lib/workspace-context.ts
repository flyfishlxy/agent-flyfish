import { createContext, useContext } from "react"

interface WorkspaceState {
  /** 当前选中的工作空间 ID */
  activeWorkspaceId: string | null
  /** 切换工作空间 */
  setActiveWorkspaceId: (id: string | null) => void
}

const WorkspaceContext = createContext<WorkspaceState>({
  activeWorkspaceId: null,
  setActiveWorkspaceId: () => {},
})

function useWorkspace() {
  return useContext(WorkspaceContext)
}

export { WorkspaceContext, useWorkspace }
export type { WorkspaceState }

import { createContext } from "react"

import type { AuthState, UserInfo, LocalAuthResult } from "../types"

// ─── 类型 ─────────────────────────────────────────────────────────

/** AuthContext 的值类型 */
export interface AuthContextValue extends AuthState {
  /** 手动触发登出 */
  logout: () => void
  /** 本地登录成功回调 */
  handleLoginSuccess?: (data: LocalAuthResult) => void
}

// 重导出类型，保持外部导入路径兼容
export type { AuthState, UserInfo, LocalAuthResult }

// ─── Context ──────────────────────────────────────────────────────

export const AuthContext = createContext<AuthContextValue | null>(null)

import { useContext } from "react"

import { AuthContext, type AuthContextValue } from "./auth-context-base"

/**
 * 获取认证状态和操作的 Hook
 *
 * @example
 * ```tsx
 * const { authenticated, loading, token, error, login, logout, handleLoginSuccess } = useAuth()
 * ```
 *
 * 必须在 AuthProvider 内使用，否则抛出错误。
 */
export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext)
  if (!ctx) {
    throw new Error("useAuth must be used within an AuthProvider")
  }
  return ctx
}

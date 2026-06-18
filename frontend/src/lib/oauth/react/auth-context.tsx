import { useCallback, useState, type ReactNode } from "react"

import { AuthContext, type AuthContextValue } from "./auth-context-base"
import { setUserId as storeUserId, clearUserId } from "../user-store"
import { useUserStore } from "@/store/user-store"
import type { AuthState, UserInfo, LocalAuthResult } from "../types"

// ─── 本地存储 Key ────────────────────────────────────────────────

const TOKEN_KEY = "agent_flyfish_token"
const USER_INFO_KEY = "agent_flyfish_user"

// ─── Helper ────────────────────────────────────────────────────

function loadFromStorage(): AuthState {
  const token = localStorage.getItem(TOKEN_KEY)
  const userInfoStr = localStorage.getItem(USER_INFO_KEY)
  if (token && userInfoStr) {
    try {
      const stored = JSON.parse(userInfoStr) as { userId: string; userName: string; roleCode: string; orgName: string }
      const userInfo: UserInfo = {
        openId: stored.userId,
        userName: stored.userName,
        loginId: stored.userId,
        mobile: stored.roleCode,
      }
      storeUserId(stored.userId)
      useUserStore.getState().setCurrentUser(userInfo)
      return { authenticated: true, loading: false, token, userInfo }
    } catch {
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USER_INFO_KEY)
    }
  }
  return { authenticated: false, loading: false }
}

// ─── 扩展 AuthContextValue ──────────────────────────────────────

interface LocalAuthContextValue extends AuthContextValue {
  /** 本地登录成功回调 */
  handleLoginSuccess: (data: LocalAuthResult) => void
}

// ─── Provider ────────────────────────────────────────────────────

interface AuthProviderProps {
  children: ReactNode
}

export function AuthProvider({ children }: AuthProviderProps) {
  const [state, setState] = useState<AuthState>(loadFromStorage)

  const handleLoginSuccess = useCallback((data: LocalAuthResult) => {
    const userInfo: UserInfo = {
      openId: data.userId,
      userName: data.userName,
      loginId: data.userId,
      mobile: data.roleCode,
    }

    localStorage.setItem(TOKEN_KEY, data.token)
    localStorage.setItem(USER_INFO_KEY, JSON.stringify({
      userId: data.userId,
      userName: data.userName,
      roleCode: data.roleCode,
      orgName: data.orgName,
    }))

    storeUserId(data.userId)
    useUserStore.getState().setCurrentUser(userInfo)

    setState({
      authenticated: true,
      loading: false,
      token: data.token,
      userInfo,
    })
  }, [])

  const logout = useCallback(() => {
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_INFO_KEY)
    clearUserId()
    useUserStore.getState().clearCurrentUser()
    setState({ authenticated: false, loading: false })
  }, [])

  return (
    <AuthContext.Provider value={{
      ...state,
      logout,
      handleLoginSuccess,
    } as LocalAuthContextValue}>
      {children}
    </AuthContext.Provider>
  )
}

export type { LocalAuthContextValue }

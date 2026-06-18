import { LoginPage, type LoginResult } from "@/pages/login-page"
import { useAuth } from "./use-auth"
import type { LocalAuthResult } from "../types"

interface AuthGuardProps {
  children: React.ReactNode
}

/**
 * 认证路由守卫组件
 *
 * - 已认证时渲染子组件
 * - 未认证时显示登录页面
 */
export function AuthGuard({ children }: AuthGuardProps) {
  const { authenticated, handleLoginSuccess } = useAuth()

  const onLoginSuccess = (data: LoginResult) => {
    if (handleLoginSuccess) {
      handleLoginSuccess(data as LocalAuthResult)
    }
  }

  if (authenticated) {
    return <>{children}</>
  }

  return <LoginPage onLoginSuccess={onLoginSuccess} />
}

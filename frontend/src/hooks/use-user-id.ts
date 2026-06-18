import { useAuth } from "@/lib/oauth"
import { getUserId } from "@/lib/oauth/user-store"

/**
 * 获取当前登录用户的 openId 作为统一用户标识。
 *
 * 优先从 React Context 实时获取，若 Context 不可用则回退到模块级 store。
 */
export function useUserId(): string {
  const { userInfo } = useAuth()
  return userInfo?.openId ?? getUserId()
}

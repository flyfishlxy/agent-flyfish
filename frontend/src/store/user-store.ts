import { create } from "zustand"

/**
 * 用户基本信息（与认证层解耦，仅保留业务所需字段）
 */
export interface SimpleUserInfo {
  openId: string
  userName: string
  loginId: string
  mobile: string
}

/**
 * 全局用户状态管理（Zustand Store）
 *
 * 缓存用户信息供所有业务模块复用，
 * 与 AuthProvider 双写同步（登录写入、登出清除）。
 */
interface UserState {
  /** 当前登录用户信息 */
  currentUser: SimpleUserInfo | null
  /** 设置当前用户信息（AuthProvider 登录成功时调用） */
  setCurrentUser: (user: SimpleUserInfo | null) => void
  /** 清除当前用户信息（AuthProvider 登出时调用） */
  clearCurrentUser: () => void
}

const useUserStore = create<UserState>((set) => ({
  currentUser: null,
  setCurrentUser: (user) => set({ currentUser: user }),
  clearCurrentUser: () => set({ currentUser: null }),
}))

// ─── 导出 Hook（React 组件内使用，订阅式）─────────────────────

/** 获取当前完整用户信息对象 */
export function useCurrentUser(): SimpleUserInfo | null {
  return useUserStore((s) => s.currentUser)
}

/** 仅获取当前用户的 openId */
export function useCurrentOpenId(): string {
  return useUserStore((s) => s.currentUser?.openId ?? "")
}

// ─── 导出函数（非 React 代码使用，快照式）────────────────────

/** 获取当前用户信息快照（工具函数/拦截器等场景） */
export function getCurrentUser(): SimpleUserInfo | null {
  return useUserStore.getState().currentUser
}

/** 获取当前 openId 快照 */
export function getCurrentOpenId(): string {
  return useUserStore.getState().currentUser?.openId ?? ""
}

// 导出原始 store（高级场景）
export { useUserStore }

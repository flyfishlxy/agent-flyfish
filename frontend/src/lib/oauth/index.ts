// ─── React 集成 ──────────────────────────────────────────────────
export { AuthProvider } from "./react/auth-context"
export { AuthGuard } from "./react/auth-guard"
export { useAuth } from "./react/use-auth"

// ─── 用户信息存储（供拦截器等非 React 代码读取 userId）────────────────
export { getUserId, setUserId, clearUserId } from "./user-store"

// ─── 类型 ────────────────────────────────────────────────────────
export type {
  AuthState,
  LocalAuthResult,
  UserInfo,
} from "./types"
export type { AuthContextValue } from "./react/auth-context-base"

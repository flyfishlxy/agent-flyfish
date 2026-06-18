// ─── 用户信息 ────────────────────────────────────────────────────

/** 用户信息 */
export interface UserInfo {
  /** 登录ID */
  loginId: string
  /** 手机号 */
  mobile: string
  /** 用户唯一标识 */
  openId: string
  /** 用户姓名 */
  userName: string
}

// ─── 认证状态 ────────────────────────────────────────────────────

/** 认证状态 */
export interface AuthState {
  /** 是否已认证 */
  authenticated: boolean
  /** 是否正在加载认证状态 */
  loading: boolean
  /** 当前 token */
  token?: string
  /** 用户信息 */
  userInfo?: UserInfo
}

// ─── 本地登录结果 ──────────────────────────────────────────────

/** 登录/注册接口返回的数据 */
export interface LocalAuthResult {
  token: string
  userId: string
  userName: string
  roleCode: string
  orgName: string
}

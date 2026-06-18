/**
 * 用户信息模块级存储
 *
 * 桥接 React Context（AuthProvider）与非 React 代码（axios 拦截器、SSE 客户端），
 * 使后者能在组件树之外读取当前用户的 openId。
 */

let _userId: string = ""

/** 设置当前用户 ID（由 AuthProvider 调用） */
export function setUserId(id: string): void {
  _userId = id
}

/** 获取当前用户 ID（供拦截器等非 React 代码调用） */
export function getUserId(): string {
  return _userId
}

/** 清除用户 ID（登出时调用） */
export function clearUserId(): void {
  _userId = ""
}

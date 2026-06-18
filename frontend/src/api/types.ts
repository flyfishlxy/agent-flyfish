/**
 * API 通用类型定义
 *
 * 与后端 infrastructure 模块的 Result<T> 对齐：
 * { code: string, message: string, data: T, success: boolean }
 */

/** 后端统一响应结构 */
export interface ApiResponse<T = unknown> {
  code: string
  message: string
  data: T
  success: boolean
}

/** 自定义请求配置扩展 */
export interface RequestConfig {
  /** 是否跳过全局错误提示（默认 false） */
  skipErrorHandler?: boolean
  /** 是否跳过 Token 注入（默认 false） */
  skipAuth?: boolean
}

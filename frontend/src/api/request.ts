import axios from "axios"
import type {
  AxiosInstance,
  AxiosRequestConfig,
  AxiosResponse,
  InternalAxiosRequestConfig,
} from "axios"
import { toast } from "sonner"

import { getUserId } from "@/lib/oauth/user-store"
import { getApiBaseUrl } from "./base-url"
import type { ApiResponse, RequestConfig } from "./types"

// ─── 常量 ────────────────────────────────────────────────────────

const BASE_URL = getApiBaseUrl()
const TIMEOUT = 30_000
const TOKEN_KEY = "agent_flyfish_token"

// ─── 辅助函数 ────────────────────────────────────────────────────

/** 从 localStorage 获取存储的 Token */
function getToken(): string | undefined {
  return localStorage.getItem(TOKEN_KEY) || undefined
}

// ─── 创建请求实例 ────────────────────────────────────────────────

const request: AxiosInstance = axios.create({
  baseURL: BASE_URL,
  timeout: TIMEOUT,
  headers: {
    "Content-Type": "application/json",
  },
})

// ─── 请求前置拦截器 ──────────────────────────────────────────────

request.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    if (!(config as RequestConfig).skipAuth) {
      const token = getToken()
      if (token) {
        config.headers.Authorization = `Bearer ${token}`
      }
    }

    // 自动注入当前用户 ID 到请求头
    const userId = getUserId()
    if (userId) {
      config.headers["X-User-Id"] = userId
    }

    // GET 请求的 data 字段转移到 params
    if (config.method?.toUpperCase() === "GET" && config.data) {
      config.params = { ...config.params, ...config.data }
      config.data = undefined
    }

    return config
  },
  (error) => {
    return Promise.reject(error)
  },
)

// ─── 响应后置拦截器 ──────────────────────────────────────────────

request.interceptors.response.use(
  (response: AxiosResponse<ApiResponse>) => {
    const config = response.config as InternalAxiosRequestConfig & RequestConfig

    const res = response.data

    // 二进制数据等非标准响应，直接返回
    if (response.config.responseType === "blob") {
      return response as unknown as AxiosResponse<ApiResponse>
    }

    // 业务成功
    if (res.success) {
      return response
    }

    // ── 业务失败分支 ──────────────────────────────────────────

    // 401 未授权 → 清 token + 跳转登录
    if (res.code === "401") {
      handleAuthExpired()
      return Promise.reject(new Error("登录已过期"))
    }

    // 其他业务错误
    if (!config.skipErrorHandler) {
      toast.error(res.message || "请求失败")
    }

    return Promise.reject(new Error(res.message || "请求失败"))
  },
  (error) => {
    // 被取消的请求静默处理
    if (axios.isCancel(error)) {
      return Promise.reject(error)
    }

    const config = error.config as InternalAxiosRequestConfig & RequestConfig

    // HTTP 401 → 清 token + 跳转登录
    if (error.response?.status === 401) {
      handleAuthExpired()
      return Promise.reject(error)
    }

    // HTTP 状态码异常处理
    if (!config?.skipErrorHandler) {
      const status = error.response?.status
      const messageMap: Record<number, string> = {
        400: "请求参数错误",
        403: "拒绝访问",
        404: "请求资源不存在",
        408: "请求超时",
        500: "服务器内部错误",
        502: "网关错误",
        503: "服务不可用",
        504: "网关超时",
      }
      toast.error(messageMap[status] || `请求异常 (${status ?? "未知"})`)
    }

    return Promise.reject(error)
  },
)

// ─── 登录过期处理 ────────────────────────────────────────────────

function handleAuthExpired(): void {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem("agent_flyfish_user")
  toast.error("登录已过期，请重新登录")
  // 刷新页面让 AuthGuard 显示登录页
  window.location.reload()
}

// ─── 导出便捷方法 ────────────────────────────────────────────────

/** GET 请求，自动解包 data */
export async function get<T = unknown>(
  url: string,
  params?: Record<string, unknown>,
  config?: AxiosRequestConfig & RequestConfig,
): Promise<T> {
  const res = await request.get<ApiResponse<T>>(url, {
    params,
    ...config,
  })
  return res.data.data
}

/** POST 请求，自动解包 data */
export async function post<T = unknown>(
  url: string,
  data?: Record<string, unknown>,
  config?: AxiosRequestConfig & RequestConfig,
): Promise<T> {
  const res = await request.post<ApiResponse<T>>(url, data, config)
  return res.data.data
}

/** PUT 请求，自动解包 data */
export async function put<T = unknown>(
  url: string,
  data?: Record<string, unknown>,
  config?: AxiosRequestConfig & RequestConfig,
): Promise<T> {
  const res = await request.put<ApiResponse<T>>(url, data, config)
  return res.data.data
}

/** DELETE 请求，自动解包 data */
export async function del<T = unknown>(
  url: string,
  params?: Record<string, unknown>,
  config?: AxiosRequestConfig & RequestConfig,
): Promise<T> {
  const res = await request.delete<ApiResponse<T>>(url, {
    params,
    ...config,
  })
  return res.data.data
}

/** PATCH 请求，自动解包 data */
export async function patch<T = unknown>(
  url: string,
  data?: Record<string, unknown>,
  config?: AxiosRequestConfig & RequestConfig,
): Promise<T> {
  const res = await request.patch<ApiResponse<T>>(url, data, config)
  return res.data.data
}

export default request

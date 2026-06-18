import axios from "axios"
import type { AppConfig } from "./types"
import { DEFAULT_APP_CONFIG } from "./types"

/**
 * 运行时从后端 API 获取应用通用配置
 *
 * 在应用初始化阶段调用，获取当前环境的功能开关等配置。
 * 获取失败时回退到默认配置（所有功能默认关闭）。
 */
export async function fetchAppConfig(): Promise<AppConfig> {
  try {
    const apiBase = import.meta.env.VITE_API_BASE_URL || "/agent-flyfish"
    const res = await axios.get<AppConfig>(`${apiBase}/api/v1/config/app`, {
      timeout: 5000,
    })
    return res.data
  } catch {
    return { ...DEFAULT_APP_CONFIG }
  }
}

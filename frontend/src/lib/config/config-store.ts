/**
 * 应用配置存储（模块级单例）
 *
 * 在应用初始化时通过 fetchAppConfig() 获取并存储，供全局任意模块读取。
 * 不依赖 React Context，可在路由定义等非组件代码中使用。
 */
import type { AppConfig } from "./types"
import { DEFAULT_APP_CONFIG } from "./types"

let config: AppConfig = { ...DEFAULT_APP_CONFIG }
let initialized = false

/** 初始化应用配置（应用启动时调用一次） */
export function initAppConfig(cfg: AppConfig): void {
  config = { ...cfg }
  initialized = true
}

/** 获取当前应用配置 */
export function getAppConfig(): AppConfig {
  return config
}

/** 是否已初始化 */
export function isAppConfigReady(): boolean {
  return initialized
}

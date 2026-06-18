/**
 * 应用配置类型定义
 *
 * 新增功能开关时在此扩展
 */

/** 后端下发的应用运行时配置 */
export interface AppConfig {
  // 预留：后续按需添加功能开关
  // 例如：healthManagementEnabled: boolean
}

/** 默认配置（API 获取失败时的回退值） */
export const DEFAULT_APP_CONFIG: AppConfig = {
}

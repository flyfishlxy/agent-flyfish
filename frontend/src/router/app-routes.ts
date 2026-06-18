import { lazy, type ComponentType } from "react"

import { ROUTE_PATHS, type AppRoutePath } from "@/constants/routes"

const NotFoundPage = lazy(() =>
  import("@/pages/not-found-page").then((m) => ({ default: m.NotFoundPage })),
)
const AgentChatPage = lazy(() =>
  import("@/pages/agentchat-page").then((m) => ({ default: m.AgentChatPage })),
)
const SearchPage = lazy(() =>
  import("@/pages/search-page").then((m) => ({ default: m.SearchPage })),
)
const ToolsPage = lazy(() =>
  import("@/pages/tools-page").then((m) => ({ default: m.ToolsPage })),
)
const AutomationPage = lazy(() =>
  import("@/pages/automation-page").then((m) => ({ default: m.AutomationPage })),
)

type AppRoute = {
  path: AppRoutePath
  Component: ComponentType
}

export function buildAppRoutes(): {
  fullscreenRoutes: AppRoute[]
  appRoutes: AppRoute[]
} {
  // 全屏路由：不受 main 容器约束
  const fullscreenRoutes: AppRoute[] = [
    { path: ROUTE_PATHS.newChat, Component: AgentChatPage },
    { path: ROUTE_PATHS.search, Component: SearchPage },
    { path: ROUTE_PATHS.tools, Component: ToolsPage },
    { path: ROUTE_PATHS.automation, Component: AutomationPage },
  ]

  // 普通路由：受 main 容器约束
  const appRoutes: AppRoute[] = [
    { path: ROUTE_PATHS.notFound, Component: NotFoundPage },
  ]

  return { fullscreenRoutes, appRoutes }
}

export type { AppRoute }

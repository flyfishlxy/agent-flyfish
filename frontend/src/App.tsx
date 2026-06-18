import { Suspense, useEffect, useState } from "react"
import { QueryClientProvider } from "@tanstack/react-query"
import { BrowserRouter, Route, Routes } from "react-router"

import { AuthGuard, AuthProvider } from "@/lib/oauth"
import { queryClient } from "@/lib/query-client"
import { Toaster } from "@/components/ui/sonner"
import { fetchAppConfig, initAppConfig } from "@/lib/config"
import { buildAppRoutes } from "@/router/app-routes"

function App() {
  const [configReady, setConfigReady] = useState(false)

  // 应用启动时从后端获取运行时配置
  useEffect(() => {
    fetchAppConfig().then((cfg) => {
      initAppConfig(cfg)
      setConfigReady(true)
    })
  }, [])

  if (!configReady) {
    return null
  }

  // 配置就绪后构建路由（此时 getAppConfig() 可用）
  const { fullscreenRoutes, appRoutes } = buildAppRoutes()

  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <AuthGuard>
          <BrowserRouter basename="/agent-flyfish">
            <Suspense>
              <Routes>
                {/* 全屏路由：不受 main 容器约束 */}
                {fullscreenRoutes.map(({ path, Component }) => (
                  <Route key={path} path={path} element={<Component />} />
                ))}

                {/* 普通路由：受 main 容器约束 */}
                <Route
                  path="*"
                  element={
                    <div className="min-h-svh bg-background text-foreground">
                      <main className="mx-auto flex w-full max-w-6xl flex-col gap-8 px-4 py-8 sm:px-6 lg:px-8">
                        <Routes>
                          {appRoutes.map(({ path, Component }) => (
                            <Route
                              key={path}
                              path={path}
                              element={<Component />}
                            />
                          ))}
                        </Routes>
                      </main>
                    </div>
                  }
                />
              </Routes>
            </Suspense>
            <Toaster position="top-right" richColors />
          </BrowserRouter>
        </AuthGuard>
      </AuthProvider>
    </QueryClientProvider>
  )
}

export default App

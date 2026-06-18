import type { ReactElement, ReactNode } from "react"
import { QueryClientProvider } from "@tanstack/react-query"
import { render, type RenderOptions } from "@testing-library/react"
import userEvent from "@testing-library/user-event"

import { createQueryClient } from "@/lib/query-client"

type CustomRenderOptions = Omit<RenderOptions, "wrapper">

function renderWithProviders(
  ui: ReactElement,
  options?: CustomRenderOptions
) {
  const queryClient = createQueryClient()

  function Providers({ children }: { children: ReactNode }) {
    return (
      <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    )
  }

  return {
    queryClient,
    user: userEvent.setup(),
    ...render(ui, { wrapper: Providers, ...options }),
  }
}

export { renderWithProviders }

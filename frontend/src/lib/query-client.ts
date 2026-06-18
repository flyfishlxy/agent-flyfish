import { QueryClient } from "@tanstack/react-query"

function createQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: {
        refetchOnWindowFocus: false,
        retry: 1,
      },
    },
  })
}

const queryClient = createQueryClient()

export { createQueryClient, queryClient }

const ROUTE_PATHS = {
  newChat: "/",
  search: "/search",
  tools: "/tools",
  automation: "/automation",
  notFound: "*",
} as const

type AppRoutePath = (typeof ROUTE_PATHS)[keyof typeof ROUTE_PATHS]

export { ROUTE_PATHS }
export type { AppRoutePath }

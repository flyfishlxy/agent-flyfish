import { type ReactNode, useState, useCallback, useEffect } from "react"
import { NavLink, useNavigate } from "react-router"
import {
  LogOutIcon,
  PanelLeftIcon,
  SettingsIcon,
  UserIcon,
  WrenchIcon,
  ClockIcon,
  SearchIcon,
  MessageSquareIcon,
  Trash2Icon,
  SquarePenIcon,
  type LucideIcon,
} from "lucide-react"
import { createContext, useContext } from "react"
import { fetchSessions, deleteSession, type SessionItem } from "@/api"

/** 会话选择回调 Context：由聊天页面提供，侧边栏直接调用 */
type SessionSelectHandler = (threadId: string) => void
const SessionSelectContext = createContext<SessionSelectHandler | null>(null)
function useSessionSelect() {
  return useContext(SessionSelectContext)
}

import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu"
import { useAuth } from "@/lib/oauth"
import { ROUTE_PATHS, type AppRoutePath } from "@/constants/routes"
import { cn } from "@/lib/utils"
import logoIcon from "@/assets/icon/logo-flyfish.svg"

type NavItem = {
  label: string
  path: Exclude<AppRoutePath, "*">
  icon: LucideIcon
}

type AppShellProps = {
  children: ReactNode
}

function buildNavItems(): NavItem[] {
  return [
    { label: "搜索", path: ROUTE_PATHS.search, icon: SearchIcon },
    { label: "工具", path: ROUTE_PATHS.tools, icon: WrenchIcon },
    { label: "自动化", path: ROUTE_PATHS.automation, icon: ClockIcon },
  ]
}

const sidebarWidthClass = {
  expanded: "w-[264px]",
  collapsed: "w-[68px]",
} as const

function AppShell({ children }: AppShellProps) {
  const [collapsed, setCollapsed] = useState(false)
  const navItems = buildNavItems()

  return (
    <div className="flex h-svh overflow-hidden bg-background text-foreground">
      <aside
        className={cn(
          "flex shrink-0 flex-col border-r border-sidebar-border/70 bg-sidebar transition-[width] duration-200 ease-in-out",
          collapsed ? sidebarWidthClass.collapsed : sidebarWidthClass.expanded
        )}
      >
        <SidebarHeader
          collapsed={collapsed}
          onToggle={() => setCollapsed((current) => !current)}
        />
        <SidebarNavigation collapsed={collapsed} items={navItems} />
        <SidebarUser collapsed={collapsed} />
      </aside>

      <main className="flex min-w-0 flex-1 flex-col overflow-hidden bg-background">{children}</main>
    </div>
  )
}

function SidebarHeader({
  collapsed,
  onToggle,
}: {
  collapsed: boolean
  onToggle: () => void
}) {
  return (
    <div
      className={cn(
        "flex h-14 shrink-0 items-center",
        collapsed ? "justify-center" : "justify-between pl-4 pr-2"
      )}
    >
      {!collapsed && (
        <div className="flex min-w-0 items-center gap-2.5">
          <img src={logoIcon} alt="Flyfish" className="size-6 shrink-0" />
          <span className="truncate text-[15px] font-semibold tracking-tight text-foreground">
            Flyfish
          </span>
        </div>
      )}
      <button
        type="button"
        aria-label={collapsed ? "展开侧边栏" : "收起侧边栏"}
        onClick={onToggle}
        className="flex size-8 items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-sidebar-accent hover:text-sidebar-accent-foreground"
      >
        <PanelLeftIcon className="size-4" />
      </button>
    </div>
  )
}

function SidebarNavigation({
  collapsed,
  items,
}: {
  collapsed: boolean
  items: NavItem[]
}) {
  const sessionSelectFromContext = useSessionSelect()
  const navigate = useNavigate()

  const [sessions, setSessions] = useState<SessionItem[]>([])
  const [deleteSessionTarget, setDeleteSessionTarget] = useState<{ threadId: string; title: string } | null>(null)

  /** 点击会话：优先使用 Context 回调（直接加载历史），否则回退到 URL navigate */
  const onConversationClick = useCallback((threadId: string) => {
    if (sessionSelectFromContext) {
      sessionSelectFromContext(threadId)
    } else {
      navigate(`${ROUTE_PATHS.newChat}?threadId=${threadId}`, { replace: true })
    }
  }, [sessionSelectFromContext, navigate])

  const loadSessions = useCallback(async () => {
    try {
      const res = await fetchSessions({ pageNumber: 1, pageSize: 5 })
      setSessions(res.results ?? [])
    } catch {
      setSessions([])
    }
  }, [])

  useEffect(() => {
    loadSessions()
  }, [loadSessions])

  const confirmDeleteSession = useCallback(async () => {
    if (!deleteSessionTarget) return
    try {
      await deleteSession(deleteSessionTarget.threadId)
      await loadSessions()
    } catch { /* ignore */ }
    setDeleteSessionTarget(null)
  }, [deleteSessionTarget, loadSessions])

  return (
    <nav
      aria-label="Flyfish 导航"
      className={cn("flex flex-1 flex-col gap-1 overflow-y-auto px-3 pb-3", collapsed && "items-center")}
    >
      {/* 新对话主按钮 */}
      <NavLink
        to={ROUTE_PATHS.newChat}
        end
        title={collapsed ? "新对话" : undefined}
        className={({ isActive }) =>
          cn(
            "group relative flex items-center rounded-lg text-sm font-medium transition-colors",
            collapsed ? "size-10 justify-center" : "h-10 w-full gap-2.5 px-3",
            isActive
              ? "bg-sidebar-accent text-sidebar-accent-foreground"
              : "border border-sidebar-border/70 bg-card text-foreground shadow-sm hover:bg-sidebar-accent hover:text-sidebar-accent-foreground"
          )
        }
      >
        <SquarePenIcon className="size-4 shrink-0" />
        {!collapsed && <span className="truncate">新对话</span>}
        {collapsed && <CollapsedTooltip label="新对话" />}
      </NavLink>

      {/* 次要导航 */}
      {items.map((item) => (
        <SidebarNavButton key={item.label} item={item} collapsed={collapsed} />
      ))}

      {/* 会话列表（平铺） */}
      {!collapsed && (
        <div className="mt-4 flex flex-col gap-0.5">
          <div className="px-3 pb-1 text-[11px] font-medium uppercase tracking-wider text-muted-foreground/60">
            最近会话
          </div>
          {sessions.length > 0 ? (
            sessions.map((session) => (
              <div
                key={session.threadId}
                className="group/conversation flex w-full items-center gap-1 rounded-lg px-1 transition-colors hover:bg-sidebar-accent"
              >
                <button
                  type="button"
                  onClick={() => onConversationClick(session.threadId)}
                  className="flex min-w-0 flex-1 items-center gap-2.5 px-2 py-2 text-left"
                >
                  <MessageSquareIcon className="size-3.5 shrink-0 text-muted-foreground/70" />
                  <span className="min-w-0 truncate text-[13px] text-foreground/70 transition-colors group-hover/conversation:text-foreground">
                    {session.title || "未命名会话"}
                  </span>
                </button>
                <button
                  type="button"
                  aria-label="删除会话"
                  onClick={(e) => {
                    e.stopPropagation()
                    setDeleteSessionTarget({ threadId: session.threadId, title: session.title || "未命名会话" })
                  }}
                  className="flex size-6 shrink-0 items-center justify-center rounded-md opacity-0 transition-opacity hover:bg-background hover:text-destructive group-hover/conversation:opacity-100"
                >
                  <Trash2Icon className="size-3.5" />
                </button>
              </div>
            ))
          ) : (
            <div className="px-3 py-1.5 text-xs text-muted-foreground/50">暂无会话</div>
          )}
        </div>
      )}

      {/* 删除确认弹窗 - 会话 */}
      <AlertDialog open={!!deleteSessionTarget} onOpenChange={(open) => { if (!open) setDeleteSessionTarget(null) }}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>确认删除会话</AlertDialogTitle>
            <AlertDialogDescription>
              确定要删除「{deleteSessionTarget?.title}」吗？此操作不可撤销。
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>取消</AlertDialogCancel>
            <AlertDialogAction onClick={confirmDeleteSession} className="bg-destructive text-destructive-foreground hover:bg-destructive/90">
              确认删除
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </nav>
  )
}

function SidebarNavButton({
  item,
  collapsed,
}: {
  item: NavItem
  collapsed: boolean
}) {
  const Icon = item.icon

  return (
    <NavLink
      to={item.path}
      end={item.path === ROUTE_PATHS.newChat}
      title={collapsed ? item.label : undefined}
      className={({ isActive }) =>
        cn(
          "group relative flex items-center rounded-lg text-sm font-medium transition-colors [&_svg]:size-4 [&_svg]:shrink-0",
          collapsed ? "size-10 justify-center" : "h-10 w-full gap-2.5 px-3",
          isActive
            ? "bg-sidebar-accent text-sidebar-accent-foreground"
            : "text-foreground/70 hover:bg-sidebar-accent hover:text-sidebar-accent-foreground"
        )
      }
    >
      <Icon />
      {!collapsed && <span className="truncate">{item.label}</span>}
      {collapsed && <CollapsedTooltip label={item.label} />}
    </NavLink>
  )
}

function CollapsedTooltip({ label }: { label: string }) {
  return (
    <div className="pointer-events-none absolute left-full top-1/2 z-50 ml-2 -translate-y-1/2 whitespace-nowrap rounded-md bg-foreground px-2.5 py-1 text-xs text-background opacity-0 shadow-md transition-opacity group-hover:opacity-100">
      {label}
    </div>
  )
}

function SidebarUser({ collapsed }: { collapsed: boolean }) {
  const { logout, userInfo } = useAuth()
  const [logoutDialogOpen, setLogoutDialogOpen] = useState(false)

  const displayName = userInfo?.userName || "未登录"
  const displayDept = userInfo?.openId || ""

  return (
    <>
      <div
        className={cn(
          "flex shrink-0 items-center border-t border-sidebar-border/70 p-3",
          collapsed ? "justify-center" : "justify-between"
        )}
      >
        <div className="flex min-w-0 items-center gap-2.5">
          <div className="flex size-8 shrink-0 items-center justify-center rounded-full bg-gradient-to-b from-primary/70 to-primary text-primary-foreground">
            <UserIcon className="size-4" />
          </div>
          {!collapsed && (
            <div className="min-w-0">
              <div className="truncate text-[13px] font-medium text-foreground">{displayName}</div>
              {displayDept && <div className="truncate text-xs text-muted-foreground">{displayDept}</div>}
            </div>
          )}
        </div>
        {!collapsed && (
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <button
                type="button"
                aria-label="设置"
                className="flex size-8 items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-sidebar-accent hover:text-sidebar-accent-foreground"
              >
                <SettingsIcon className="size-4" />
              </button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-40">
              <DropdownMenuItem
                className="gap-2"
                onClick={() => setLogoutDialogOpen(true)}
              >
                <LogOutIcon className="size-4" />
                退出登录
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        )}
        {collapsed && (
          <button
            type="button"
            aria-label="设置"
            onClick={() => setLogoutDialogOpen(true)}
            className="ml-1 flex size-8 items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-sidebar-accent hover:text-sidebar-accent-foreground"
          >
            <SettingsIcon className="size-4" />
          </button>
        )}
      </div>

      <AlertDialog open={logoutDialogOpen} onOpenChange={setLogoutDialogOpen}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>确认退出登录</AlertDialogTitle>
            <AlertDialogDescription>
              退出后需要重新登录才能继续使用，是否确认退出？
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>取消</AlertDialogCancel>
            <AlertDialogAction onClick={logout}>确认退出</AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  )
}

function ContentPlaceholder({
  title,
  description,
}: {
  title: string
  description: string
}) {
  return (
    <section className="flex h-full items-center justify-center px-8 pb-16">
      <div className="flex w-full max-w-4xl flex-col items-center justify-center gap-5 rounded-2xl border border-dashed border-border bg-card px-8 py-20 text-center">
        <div className="flex size-16 items-center justify-center rounded-2xl bg-accent text-accent-foreground">
          <WrenchIcon className="size-7" />
        </div>
        <div className="flex flex-col gap-2">
          <h1 className="text-xl font-semibold text-foreground">{title}</h1>
          <p className="text-sm leading-6 text-muted-foreground">{description}</p>
        </div>
      </div>
    </section>
  )
}

export { AppShell, ContentPlaceholder, SessionSelectContext, useSessionSelect }

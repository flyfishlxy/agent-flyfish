import { type ReactNode, useState, useCallback, useEffect, useRef } from "react"
import { NavLink, useNavigate } from "react-router"
import {
  BotIcon,
  BrainCircuitIcon,
  LogOutIcon,
  PanelLeftIcon,
  SettingsIcon,
  UserIcon,
  WrenchIcon,
  ClockIcon,
  SearchIcon,
  FolderOpenIcon,
  CheckIcon,
  LoaderCircleIcon,
  MessageSquareIcon,
  ChevronDownIcon,
  ChevronRightIcon,
  MoreHorizontalIcon,
  Trash2Icon,
  type LucideIcon,
} from "lucide-react"
import { createContext, useContext } from "react"
import { createWorkspace, deleteWorkspace, fetchWorkspaces, fetchSessions, deleteSession, migrateOrphanConversations, type Workspace, type SessionItem } from "@/api"
import { WorkspaceContext, useWorkspace } from "@/lib/workspace-context"

/** 会话选择回调 Context：由聊天页面提供，侧边栏直接调用 */
type SessionSelectHandler = (threadId: string, workspaceId?: string | null) => void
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
import {
  Popover,
  PopoverContent,
  PopoverTrigger,
} from "@/components/ui/popover"
import { useAuth } from "@/lib/oauth"
import { ROUTE_PATHS, type AppRoutePath } from "@/constants/routes"
import { cn } from "@/lib/utils"
import logoIcon from "@/assets/icon/logo-flyfishx.svg"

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
    { label: "新对话", path: ROUTE_PATHS.newChat, icon: BotIcon },
    { label: "搜索", path: ROUTE_PATHS.search, icon: SearchIcon },
    { label: "工具", path: ROUTE_PATHS.tools, icon: WrenchIcon },
    { label: "自动化", path: ROUTE_PATHS.automation, icon: ClockIcon },
  ]
}

const sidebarWidthClass = {
  expanded: "w-[260px]",
  collapsed: "w-20",
} as const

function AppShell({ children }: AppShellProps) {
  const [collapsed, setCollapsed] = useState(false)
  const [activeWorkspaceId, setActiveWorkspaceId] = useState<string | null>(null)
  const [workspaces, setWorkspaces] = useState<Workspace[]>([])
  const [creating, setCreating] = useState(false)
  const navItems = buildNavItems()

  // 加载工作空间列表，并自动将孤儿会话迁移到 test 工作空间
  const loadWorkspaces = useCallback(async () => {
    try {
      const list = await fetchWorkspaces()
      setWorkspaces(list)
      // 自动将无归属会话迁移到 test 工作空间
      const testWs = list.find((w) => w.name.toLowerCase() === "test")
      if (testWs) {
        migrateOrphanConversations(String(testWs.id)).catch(() => {})
      }
    } catch {
      setWorkspaces([])
    }
  }, [])

  useEffect(() => {
    loadWorkspaces()
  }, [loadWorkspaces])

  // 创建工作空间
  const handleCreateWorkspace = useCallback(async (name: string) => {
    if (!name) return

    const existing = workspaces.find(
      (ws) => ws.name.toLowerCase() === name.toLowerCase()
    )
    if (existing) {
      setActiveWorkspaceId(String(existing.id))
      // 如果是 "test" 工作空间，自动迁移孤儿会话
      if (name.toLowerCase() === "test") {
        migrateOrphanConversations(String(existing.id)).catch(() => {})
      }
      return
    }

    setCreating(true)
    try {
      const ws = await createWorkspace({
        name,
        path: name,
        icon: "📂",
        color: "#3B82F6",
      })
      setWorkspaces((prev) => [...prev, ws])
      setActiveWorkspaceId(String(ws.id))
      // 如果创建的是 test，自动迁移
      if (name.toLowerCase() === "test") {
        migrateOrphanConversations(String(ws.id)).catch(() => {})
      }
    } catch {
      // ignore
    } finally {
      setCreating(false)
    }
  }, [workspaces])

  // 删除工作空间
  const handleDeleteWorkspace = useCallback(async (id: string) => {
    try {
      await deleteWorkspace(id)
      setWorkspaces((prev) => prev.filter((ws) => String(ws.id) !== id))
      if (activeWorkspaceId === id) {
        setActiveWorkspaceId(null)
      }
    } catch {
      // ignore
    }
  }, [activeWorkspaceId])

  return (
    <WorkspaceContext.Provider value={{ activeWorkspaceId, setActiveWorkspaceId }}>
      <div className="flex h-svh overflow-hidden bg-white text-[#232833]">
        <aside
          className={cn(
            "flex shrink-0 flex-col bg-[#f3f6fc] transition-[width] duration-200",
            collapsed ? sidebarWidthClass.collapsed : sidebarWidthClass.expanded
          )}
        >
          <SidebarHeader
            collapsed={collapsed}
            onToggle={() => setCollapsed((current) => !current)}
          />
          <SidebarNavigation
            collapsed={collapsed}
            items={navItems}
            workspaces={workspaces}
            activeWorkspaceId={activeWorkspaceId}
            onSelectWorkspace={setActiveWorkspaceId}
            onCreateWorkspace={handleCreateWorkspace}
            onDeleteWorkspace={handleDeleteWorkspace}
            creating={creating}
          />
          <SidebarUser collapsed={collapsed} />
        </aside>

        <main className="flex min-w-0 flex-1 flex-col overflow-hidden bg-white">{children}</main>
      </div>
    </WorkspaceContext.Provider>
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
        "flex h-20 items-center",
        collapsed ? "justify-center" : "justify-between px-8"
      )}
    >
      {!collapsed && (
        <div className="flex min-w-0 items-center gap-3">
          <BrandMark />
          <span className="truncate text-xl font-medium leading-none text-[#232833]">
            FlyfishX
          </span>
        </div>
      )}
      <button
        type="button"
        aria-label={collapsed ? "展开侧边栏" : "收起侧边栏"}
        onClick={onToggle}
        className="flex size-9 items-center justify-center rounded-lg text-[#232833] transition-colors hover:bg-[#e7ecf5]"
      >
        <PanelLeftIcon />
      </button>
    </div>
  )
}

function BrandMark() {
  return (
    <img src={logoIcon} alt="Logo" className="size-8 shrink-0" />
  )
}

function SidebarNavigation({
  collapsed,
  items,
  workspaces,
  activeWorkspaceId,
  onSelectWorkspace,
  onCreateWorkspace,
  onDeleteWorkspace,
  creating,
}: {
  collapsed: boolean
  items: NavItem[]
  workspaces: Workspace[]
  activeWorkspaceId: string | null
  onSelectWorkspace: (id: string | null) => void
  onCreateWorkspace: (name: string) => void
  onDeleteWorkspace: (id: string) => void
  creating: boolean
}) {
  const sessionSelectFromContext = useSessionSelect()
  const navigate = useNavigate()

  /** 点击会话：优先使用 Context 回调（直接加载历史），否则回退到 URL navigate */
  const onConversationClick = useCallback((threadId: string, workspaceId: string | null) => {
    if (sessionSelectFromContext) {
      sessionSelectFromContext(threadId, workspaceId)
    } else {
      let url = `${ROUTE_PATHS.newChat}?threadId=${threadId}`
      if (workspaceId) url += `&workspaceId=${workspaceId}`
      navigate(url, { replace: true })
    }
  }, [sessionSelectFromContext, navigate])

  const [popoverOpen, setPopoverOpen] = useState(false)
  const [newName, setNewName] = useState("")
  const inputRef = useRef<HTMLInputElement>(null)
  // 每个工作空间的会话缓存：workspaceId → SessionItem[]
  const [sessionsMap, setSessionsMap] = useState<Record<string, SessionItem[]>>({})
  // 展开的工作空间 ID 集合
  const [expandedIds, setExpandedIds] = useState<Set<string>>(new Set())
  // 删除确认弹窗（工作空间）
  const [deleteTarget, setDeleteTarget] = useState<{ id: string; name: string } | null>(null)
  // 删除确认弹窗（会话）
  const [deleteSessionTarget, setDeleteSessionTarget] = useState<{ threadId: string; title: string; workspaceId: string } | null>(null)

  const handleCreate = () => {
    if (!newName.trim() || creating) return
    onCreateWorkspace(newName.trim())
    setNewName("")
    setPopoverOpen(false)
  }

  /** 加载指定工作空间的会话列表 */
  const loadWorkspaceSessions = useCallback(async (workspaceId: string) => {
    if (sessionsMap[workspaceId]) return // 已加载过
    try {
      const res = await fetchSessions({ pageNumber: 1, pageSize: 20, workspaceId })
      setSessionsMap((prev) => ({ ...prev, [workspaceId]: res.results ?? [] }))
    } catch {
      setSessionsMap((prev) => ({ ...prev, [workspaceId]: [] }))
    }
  }, [sessionsMap])

  /** 切换工作空间展开/折叠 */
  const toggleExpand = useCallback((workspaceId: string, e?: React.MouseEvent) => {
    e?.stopPropagation()
    setExpandedIds((prev) => {
      const next = new Set(prev)
      if (next.has(workspaceId)) {
        next.delete(workspaceId)
      } else {
        next.add(workspaceId)
        loadWorkspaceSessions(workspaceId)
      }
      return next
    })
  }, [loadWorkspaceSessions])

  /** 选择工作空间 */
  const selectWorkspace = useCallback((workspaceId: string) => {
    onSelectWorkspace(workspaceId)
    // 自动展开（如果当前折叠）
    if (!expandedIds.has(workspaceId)) {
      setExpandedIds((prev) => { const n = new Set(prev); n.add(workspaceId); return n })
      loadWorkspaceSessions(workspaceId)
    }
  }, [expandedIds, loadWorkspaceSessions, onSelectWorkspace])

  /** 确认删除工作空间 */
  const confirmDelete = useCallback(async () => {
    if (!deleteTarget) return
    await onDeleteWorkspace(deleteTarget.id)
    // 清理本地缓存
    setSessionsMap((prev) => {
      const next = { ...prev }
      delete next[deleteTarget.id]
      return next
    })
    setExpandedIds((prev) => {
      const next = new Set(prev)
      next.delete(deleteTarget.id)
      return next
    })
    setDeleteTarget(null)
  }, [deleteTarget, onDeleteWorkspace])

  /** 确认删除会话 */
  const confirmDeleteSession = useCallback(async () => {
    if (!deleteSessionTarget) return
    try {
      await deleteSession(deleteSessionTarget.threadId)
      // 从本地缓存中移除
      const wsId = deleteSessionTarget.workspaceId
      setSessionsMap((prev) => {
        const existing = prev[wsId] ?? []
        return { ...prev, [wsId]: existing.filter((s) => s.threadId !== deleteSessionTarget.threadId) }
      })
    } catch { /* ignore */ }
    setDeleteSessionTarget(null)
  }, [deleteSessionTarget])

  return (
    <nav
      aria-label="FlyfishX 导航"
      className={cn("flex flex-1 flex-col gap-3 px-4 overflow-y-auto", collapsed && "items-center")}
    >
      {items.map((item) => (
        <SidebarNavButton key={item.label} item={item} collapsed={collapsed} />
      ))}

      {/* 工作空间按钮 + 创建 Popover */}
      <Popover open={popoverOpen} onOpenChange={(open) => {
        setPopoverOpen(open)
        if (open) setTimeout(() => inputRef.current?.focus(), 0)
      }}>
        <PopoverTrigger asChild>
          <button
            type="button"
            title={collapsed ? "工作空间" : undefined}
            className={cn(
              "group relative flex h-14 items-center rounded-xl text-sm font-medium transition-colors [&_svg]:size-5",
              collapsed ? "size-14 justify-center" : "w-full gap-3 px-5",
              "text-[#748094]/50 hover:bg-[#e7ecf5] hover:text-[#232833]"
            )}
          >
            {!collapsed && (
              <span className="truncate flex-1 text-left">
                工作空间
              </span>
            )}
            <FolderOpenIcon />
            {/* 折叠态 hover tooltip */}
            {collapsed && (
              <div className="pointer-events-none absolute left-full top-1/2 z-50 ml-2 -translate-y-1/2 whitespace-nowrap rounded-md bg-[#232833] px-2.5 py-1 text-xs text-white opacity-0 shadow-md transition-opacity group-hover:opacity-100">
                工作空间
              </div>
            )}
          </button>
        </PopoverTrigger>

        <PopoverContent align="start" sideOffset={4} className="w-64 p-0 shadow-lg">
          {/* 新建工作空间输入 */}
          <div className="border-b border-border/40 p-2">
            <div className="flex items-center gap-2">
              <input
                ref={inputRef}
                value={newName}
                onChange={(e) => setNewName(e.target.value)}
                onKeyDown={(e) => { if (e.key === "Enter") handleCreate() }}
                placeholder="输入工作空间名称"
                disabled={creating}
                className="flex-1 rounded-md border border-border/50 bg-background px-2.5 py-1.5 text-sm placeholder:text-muted-foreground/50 focus:outline-none focus:ring-1 focus:ring-primary/30"
              />
              <button
                type="button"
                onClick={handleCreate}
                disabled={!newName.trim() || creating}
                className="flex size-8 shrink-0 items-center justify-center rounded-md bg-primary/10 text-primary transition-colors hover:bg-primary/20 disabled:opacity-40"
              >
                {creating ? <LoaderCircleIcon className="size-4 animate-spin" /> : <CheckIcon className="size-4" />}
              </button>
            </div>
          </div>

          {workspaces.length > 0 ? (
            <div className="max-h-48 overflow-y-auto p-1">
              <div className="px-2.5 py-1.5 text-[10px] font-medium text-muted-foreground/60 uppercase tracking-wider">最近</div>
              {workspaces.map((ws) => (
                <button
                  key={ws.id}
                  type="button"
                  onClick={() => { selectWorkspace(String(ws.id)); setPopoverOpen(false) }}
                  className="flex w-full items-center gap-2.5 rounded-md px-2.5 py-2 text-left transition-colors hover:bg-muted/50"
                >
                  <span
                    className="flex size-6 shrink-0 items-center justify-center rounded-md text-xs"
                    style={{ backgroundColor: ws.color + "18", color: ws.color }}
                  >{ws.icon || "📁"}</span>
                  <p className="truncate text-sm text-foreground">{ws.name}</p>
                  {String(ws.id) === activeWorkspaceId && <CheckIcon className="size-4 shrink-0 text-primary" />}
                </button>
              ))}
            </div>
          ) : (
            !creating && (
              <div className="px-2.5 py-4 text-center text-xs text-muted-foreground/50">
                输入名称来创建工作空间
              </div>
            )
          )}
        </PopoverContent>
      </Popover>

      {/* 展开态：工作空间 + 会话列表 */}
      {!collapsed && workspaces.length > 0 && (
        <div className="flex flex-col gap-0.5 -mt-1">
          {workspaces.map((ws) => {
            const wsId = String(ws.id)
            const isExpanded = expandedIds.has(wsId)
            const sessions = sessionsMap[wsId] ?? []
            const isActive = wsId === activeWorkspaceId

            return (
              <div key={ws.id}>
                {/* 工作空间标题行 */}
                <div
                  className={cn(
                    "group flex w-full items-center gap-1.5 rounded-lg px-1.5 py-1.5 text-sm transition-colors",
                    isActive ? "bg-[#e7ecf5] text-[#232833] font-medium" : "text-[#5a6578] hover:bg-[#e7ecf5]/60 hover:text-[#232833]"
                  )}
                >
                  {/* 折叠箭头：默认隐藏，hover 显示 */}
                  <button
                    type="button"
                    onClick={(e) => toggleExpand(wsId, e)}
                    className="flex size-5 shrink-0 items-center justify-center rounded opacity-0 transition-opacity group-hover:opacity-100 hover:bg-[#d0d8e8]/50"
                  >
                    {isExpanded
                      ? <ChevronDownIcon className="size-3.5" />
                      : <ChevronRightIcon className="size-3.5" />
                    }
                  </button>

                  {/* 工作空间图标 + 名称 → 点击选中；名称默认隐藏，hover 显示 */}
                  <button
                    type="button"
                    onClick={() => selectWorkspace(wsId)}
                    className="flex min-w-0 flex-1 items-center gap-2 text-left"
                    title={ws.name}
                  >
                    <span
                      className="flex size-5 shrink-0 items-center justify-center rounded text-xs"
                      style={{ backgroundColor: ws.color + "18", color: ws.color }}
                    >{ws.icon || "📁"}</span>
                    <span className="truncate">{ws.name}</span>
                  </button>

                  {/* 更多操作按钮（hover 显示） */}
                  <DropdownMenu>
                    <DropdownMenuTrigger asChild>
                      <button
                        type="button"
                        className="flex size-5 shrink-0 items-center justify-center rounded opacity-0 transition-opacity group-hover:opacity-100 hover:bg-[#d0d8e8]/50"
                        onClick={(e) => e.stopPropagation()}
                      >
                        <MoreHorizontalIcon className="size-3.5" />
                      </button>
                    </DropdownMenuTrigger>
                    <DropdownMenuContent align="end" className="w-32">
                      <DropdownMenuItem
                        className="gap-2 text-destructive focus:text-destructive"
                        onClick={() => setDeleteTarget({ id: wsId, name: ws.name })}
                      >
                        <Trash2Icon className="size-3.5" />
                        删除工作空间
                      </DropdownMenuItem>
                    </DropdownMenuContent>
                  </DropdownMenu>
                </div>

                {/* 会话列表（展开态） */}
                {isExpanded && sessions.length > 0 && (
                  <div className="ml-4 border-l border-[#d8dfec]/60 py-0.5 pl-2 space-y-0.5">
                    {sessions.map((session) => (
                      <div
                        key={session.threadId}
                        className="group/conversation flex w-full items-center gap-2 rounded-md px-2 py-1.5 transition-colors hover:bg-[#e7ecf5]"
                      >
                        <button
                          type="button"
                          onClick={() => onConversationClick(session.threadId, session.workspaceId)}
                          className="flex min-w-0 flex-1 items-center gap-2 text-left"
                        >
                          <MessageSquareIcon className="size-3 shrink-0 text-[#9ba5b7]" />
                          <span className="min-w-0 truncate text-xs text-[#5a6578] group-hover/conversation:text-[#232833]">
                            {session.title || "未命名会话"}
                          </span>
                        </button>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation()
                            setDeleteSessionTarget({ threadId: session.threadId, title: session.title || "未命名会话", workspaceId: wsId })
                          }}
                          className="flex size-5 shrink-0 items-center justify-center rounded opacity-0 transition-opacity group-hover/conversation:opacity-100 hover:bg-[#d0d8e8]/50 hover:text-destructive"
                        >
                          <Trash2Icon className="size-3" />
                        </button>
                      </div>
                    ))}
                  </div>
                )}

                {/* 展开但无会话 */}
                {isExpanded && sessions.length === 0 && sessionsMap[wsId] !== undefined && (
                  <div className="ml-4 pl-2 py-1 text-xs text-[#b0b9c6]">暂无会话</div>
                )}
              </div>
            )
          })}
        </div>
      )}

      {/* 折叠态：工作空间图标，hover 显示名称 */}
      {collapsed && workspaces.map((ws) => (
        <div key={ws.id} className="group relative">
          <button
            type="button"
            onClick={() => onSelectWorkspace(String(ws.id))}
            className={cn(
              "flex size-14 items-center justify-center rounded-xl transition-colors",
              String(ws.id) === activeWorkspaceId
                ? "bg-[#e7ecf5] text-[#232833]"
                : "text-[#5a6578] hover:bg-[#e7ecf5]/60"
            )}
          >
            <span
              className="flex size-6 items-center justify-center rounded text-xs"
              style={{ backgroundColor: ws.color + "18", color: ws.color }}
            >{ws.icon || "📁"}</span>
          </button>
          {/* hover 名称标签 */}
          <div className="pointer-events-none absolute left-full top-1/2 z-50 ml-2 -translate-y-1/2 whitespace-nowrap rounded-md bg-[#232833] px-2.5 py-1 text-xs text-white opacity-0 shadow-md transition-opacity group-hover:opacity-100">
            {ws.name}
          </div>
        </div>
      ))}

      {/* 删除确认弹窗 - 工作空间 */}
      <AlertDialog open={!!deleteTarget} onOpenChange={(open) => { if (!open) setDeleteTarget(null) }}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>确认删除工作空间</AlertDialogTitle>
            <AlertDialogDescription>
              确定要删除「{deleteTarget?.name}」吗？该工作空间下的所有会话也将被删除，此操作不可撤销。
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>取消</AlertDialogCancel>
            <AlertDialogAction onClick={confirmDelete} className="bg-destructive text-white hover:bg-destructive/90">
              确认删除
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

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
            <AlertDialogAction onClick={confirmDeleteSession} className="bg-destructive text-white hover:bg-destructive/90">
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
          "group relative flex h-14 items-center rounded-xl text-sm font-medium transition-colors [&_svg]:size-5",
          collapsed ? "size-14 justify-center" : "w-full gap-3 px-5",
          isActive
            ? "bg-[#e7ecf5] text-[#232833]"
            : "text-[#232833] hover:bg-[#e7ecf5]"
        )
      }
    >
      <Icon />
      {!collapsed && (
        <span className="truncate">{item.label}</span>
      )}
      {/* 折叠态 hover tooltip */}
      {collapsed && (
        <div className="pointer-events-none absolute left-full top-1/2 z-50 ml-2 -translate-y-1/2 whitespace-nowrap rounded-md bg-[#232833] px-2.5 py-1 text-xs text-white opacity-0 shadow-md transition-opacity group-hover:opacity-100">
          {item.label}
        </div>
      )}
    </NavLink>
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
          "flex h-20 items-center px-6",
          collapsed ? "justify-center px-0" : "justify-between"
        )}
      >
        <div className="flex min-w-0 items-center gap-3">
          <div className="flex size-10 shrink-0 items-center justify-center rounded-full bg-gradient-to-b from-[#d5dae7] to-[#98a6bc] text-white">
            <UserIcon />
          </div>
          {!collapsed && (
            <div className="min-w-0">
              <div className="truncate text-sm font-medium text-[#232833]">{displayName}</div>
              <div className="truncate text-xs text-[#748094]">{displayDept}</div>
            </div>
          )}
        </div>
        {!collapsed && (
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <button
                type="button"
                aria-label="设置"
                className="flex size-9 items-center justify-center rounded-lg text-[#232833] transition-colors hover:bg-[#e7ecf5]"
              >
                <SettingsIcon />
              </button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-40">
              <DropdownMenuItem
                className="gap-2 text-[#232833]"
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
            className="flex size-10 items-center justify-center rounded-lg text-[#748094] transition-colors hover:bg-[#e7ecf5] hover:text-[#232833]"
          >
            <SettingsIcon />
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
      <div className="flex w-full max-w-4xl flex-col items-center justify-center gap-5 rounded-2xl border border-dashed border-[#c1cad9] bg-[#f8faff] px-8 py-20 text-center">
        <div className="flex size-16 items-center justify-center rounded-2xl bg-[#eef4ff] text-[#3e7fee]">
          <BrainCircuitIcon />
        </div>
        <div className="flex flex-col gap-2">
          <h1 className="text-xl font-medium text-[#232833]">{title}</h1>
          <p className="text-sm leading-6 text-[#748094]">{description}</p>
        </div>
      </div>
    </section>
  )
}

export { AppShell, ContentPlaceholder, useWorkspace, SessionSelectContext }

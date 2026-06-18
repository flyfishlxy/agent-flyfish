import { useState, useEffect, useCallback } from "react"
import { useSearchParams } from "react-router"
import { ChatHeader } from "@/components/agentchat/chat-header"
import { ChatWelcome } from "@/components/agentchat/chat-welcome"
import { ChatMessageList } from "@/components/agentchat/chat-message-list"
import { ChatInputBar } from "@/components/agentchat/chat-input-bar"
import { TurnDetailPanel } from "@/components/agentchat/turn-detail-panel"
import { AppShell, useWorkspace, SessionSelectContext } from "@/components/layouts/app-shell"
import { useAguiChat } from "@/hooks/use-agui-chat"
import { useChatHistory } from "@/hooks/use-chat-history"
import type { AgentTurn } from "@/lib/agui/types"

function AgentChatPage() {
  const { items, isLoading, error, sendMessage, submitToolResult, clearMessages, abort, loadHistory, setWorkspaceId } = useAguiChat()
  const { isLoadingHistory, loadHistory: fetchHistory } = useChatHistory()
  const [inputValue, setInputValue] = useState("")
  const { activeWorkspaceId, setActiveWorkspaceId } = useWorkspace()
  const [activeThreadId, setActiveThreadId] = useState<string | null>(null)
  const [searchParams, setSearchParams] = useSearchParams()

  // 同步工作空间 ID 到聊天 hook，使后续对话关联该工作空间
  useEffect(() => {
    setWorkspaceId(activeWorkspaceId)
  }, [activeWorkspaceId, setWorkspaceId])

  const [activeTurnId, setActiveTurnId] = useState<string | null>(null)
  const activeTurn = activeTurnId
    ? (items.find((item): item is AgentTurn => "steps" in item && item.id === activeTurnId) ?? null)
    : null

  const handleSend = async (text: string) => {
    setInputValue("")
    await sendMessage(text)
  }

  const handleTurnClick = (turn: AgentTurn) => {
    setActiveTurnId((prev) => (prev === turn.id ? null : turn.id))
  }

  const handleNewSession = useCallback(() => {
    setActiveTurnId(null)
    setActiveThreadId(null)
    clearMessages()
  }, [clearMessages])

  const handleSessionSelect = useCallback(async (threadId: string, workspaceId?: string | null) => {
    // 先设置工作空间（如果不一致），再加载历史
    if (workspaceId && workspaceId !== activeWorkspaceId) {
      setActiveWorkspaceId(workspaceId)
    }
    setActiveTurnId(null)
    setActiveThreadId(threadId)
    const historyItems = await fetchHistory(threadId)
    loadHistory(threadId, historyItems)
  }, [activeWorkspaceId, setActiveWorkspaceId, fetchHistory, loadHistory])

  // 从 URL 参数恢复会话（搜索页跳转等场景，只在挂载时执行一次）
  useEffect(() => {
    const urlThreadId = searchParams.get("threadId")
    const urlWorkspaceId = searchParams.get("workspaceId")
    if (urlThreadId) {
      handleSessionSelect(urlThreadId, urlWorkspaceId)
      setSearchParams({}, { replace: true })
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // 当工作空间切换时（非会话恢复），新建会话
  // 用 activeThreadId 判断：如果当前已有活跃会话，说明是 handleSessionSelect 设置的，不清空
  useEffect(() => {
    if (activeThreadId) return
    handleNewSession()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeWorkspaceId])

  return (
    <SessionSelectContext.Provider value={handleSessionSelect}>
      <AppShell>
        <div className="flex h-full flex-col bg-background">
          <ChatHeader onNewSession={handleNewSession} />

          <div className="flex flex-1 overflow-hidden">
            {/* 对话区域 */}
            <div className="flex flex-1 flex-col overflow-hidden">
              {items.length === 0 && !isLoadingHistory ? (
                <ChatWelcome />
              ) : (
                <ChatMessageList
                  items={items}
                  isLoading={isLoading || isLoadingHistory}
                  activeTurnId={activeTurnId}
                  onTurnClick={handleTurnClick}
                  onToolResult={submitToolResult}
                />
              )}

              {error && (
                <div className="mx-6 mb-2 rounded-lg border border-destructive/20 bg-destructive/8 px-4 py-2.5 text-xs text-destructive">
                  {error}
                </div>
              )}

              <ChatInputBar
                value={inputValue}
                onChange={setInputValue}
                onSend={handleSend}
                isLoading={isLoading}
                onAbort={abort}
                workspaceId={activeWorkspaceId}
                onWorkspaceChange={setActiveWorkspaceId}
              />
            </div>

            {activeTurn && (
              <TurnDetailPanel
                turn={activeTurn}
                onClose={() => setActiveTurnId(null)}
              />
            )}
          </div>
        </div>
      </AppShell>
    </SessionSelectContext.Provider>
  )
}

export { AgentChatPage }

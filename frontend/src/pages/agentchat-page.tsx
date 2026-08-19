import { useState, useEffect, useCallback, useRef } from "react"
import { useSearchParams } from "react-router"
import { ChatHeader } from "@/components/agentchat/chat-header"
import { ChatWelcome } from "@/components/agentchat/chat-welcome"
import { ChatMessageList } from "@/components/agentchat/chat-message-list"
import { ChatInputBar, type ChatInputBarHandle } from "@/components/agentchat/chat-input-bar"
import { TurnDetailPanel } from "@/components/agentchat/turn-detail-panel"
import { AppShell, SessionSelectContext } from "@/components/layouts/app-shell"
import { useAguiChat } from "@/hooks/use-agui-chat"
import { useChatHistory } from "@/hooks/use-chat-history"
import type { AgentTurn } from "@/lib/agui/types"
import type { SkillItem } from "@/api"

function AgentChatPage() {
  const { items, isLoading, error, sendMessage, submitToolResult, clearMessages, abort, loadHistory } = useAguiChat()
  const { isLoadingHistory, loadHistory: fetchHistory } = useChatHistory()
  const [inputValue, setInputValue] = useState("")
  const [activeTurnId, setActiveTurnId] = useState<string | null>(null)
  const [selectedAgent, setSelectedAgent] = useState<SkillItem | null>(null)
  const [searchParams, setSearchParams] = useSearchParams()
  const inputBarRef = useRef<ChatInputBarHandle>(null)

  const activeTurn = activeTurnId
    ? (items.find((item): item is AgentTurn => "steps" in item && item.id === activeTurnId) ?? null)
    : null

  const handleSend = async (text: string) => {
    setInputValue("")
    await sendMessage(text, selectedAgent?.id)
  }

  // 欢迎页点击建议卡片：写入输入框并聚焦，让用户确认后再发送
  const handleWelcomePick = useCallback((text: string) => {
    setInputValue(text)
    // 等受控值生效后再聚焦（同一个 React 事件循环里 setState 是异步的）
    requestAnimationFrame(() => inputBarRef.current?.focus())
  }, [])

  const handleTurnClick = (turn: AgentTurn) => {
    setActiveTurnId((prev) => (prev === turn.id ? null : turn.id))
  }

  const handleNewSession = useCallback(() => {
    setActiveTurnId(null)
    clearMessages()
  }, [clearMessages])

  const handleSessionSelect = useCallback(async (threadId: string) => {
    setActiveTurnId(null)
    const historyItems = await fetchHistory(threadId)
    loadHistory(threadId, historyItems)
  }, [fetchHistory, loadHistory])

  // 从 URL 参数恢复会话（搜索页跳转等场景，只在挂载时执行一次）
  useEffect(() => {
    const urlThreadId = searchParams.get("threadId")
    if (urlThreadId) {
      handleSessionSelect(urlThreadId)
      setSearchParams({}, { replace: true })
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  return (
    <SessionSelectContext.Provider value={handleSessionSelect}>
      <AppShell>
        <div className="flex h-full flex-col bg-background">
          <ChatHeader onNewSession={handleNewSession} />

          <div className="flex flex-1 overflow-hidden">
            {/* 对话区域 */}
            <div className="flex flex-1 flex-col overflow-hidden">
              {items.length === 0 && !isLoadingHistory ? (
                <ChatWelcome onPick={handleWelcomePick} />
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
                ref={inputBarRef}
                value={inputValue}
                onChange={setInputValue}
                onSend={handleSend}
                isLoading={isLoading}
                onAbort={abort}
                selectedAgent={selectedAgent}
                onAgentSelect={setSelectedAgent}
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

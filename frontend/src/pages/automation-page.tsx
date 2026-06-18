import { useEffect, useState } from "react"
import {
  Clock,
  Play,
  Pause,
  Plus,
  Trash2,
  ChevronRight,
  ArrowLeft,
  Zap,
  MessageSquare,
  RotateCcw,
  CheckCircle2,
  XCircle,
  Loader2,
} from "lucide-react"
import { AppShell } from "@/components/layouts/app-shell"
import {
  fetchAutomations,
  createAutomation,
  deleteAutomation,
  toggleAutomation,
  triggerAutomationRun,
  fetchAutomationRuns,
  type AutomationTask,
  type AutomationRun,
} from "@/api"
import { Button } from "@/components/ui/button"

const SCHEDULE_PRESETS = [
  { label: "每小时", schedule: "0 */1 * * *" },
  { label: "每 6 小时", schedule: "0 */6 * * *" },
  { label: "每天 09:00", schedule: "0 9 * * *" },
  { label: "每天 18:00", schedule: "0 18 * * *" },
  { label: "每周一 09:00", schedule: "0 9 * * 1" },
  { label: "每月 1 日", schedule: "0 9 1 * *" },
]

function AutomationPage() {
  const [tasks, setTasks] = useState<AutomationTask[]>([])
  const [loading, setLoading] = useState(true)
  const [showCreate, setShowCreate] = useState(false)
  const [selectedTask, setSelectedTask] = useState<AutomationTask | null>(null)
  const [runs, setRuns] = useState<AutomationRun[]>([])

  const loadTasks = () => {
    fetchAutomations()
      .then(setTasks)
      .catch(() => {})
      .finally(() => setLoading(false))
  }

  useEffect(() => { loadTasks() }, [])

  const handleToggle = async (id: string) => {
    try {
      const updated = await toggleAutomation(id)
      setTasks((prev) => prev.map((t) => (t.id === id ? updated : t)))
      if (selectedTask?.id === id) setSelectedTask(updated)
    } catch {}
  }

  const handleDelete = async (id: string) => {
    try {
      await deleteAutomation(id)
      setTasks((prev) => prev.filter((t) => t.id !== id))
      if (selectedTask?.id === id) setSelectedTask(null)
    } catch {}
  }

  const handleTrigger = async (id: string) => {
    try {
      await triggerAutomationRun(id)
      loadTasks()
      if (selectedTask?.id === id) loadRuns(id)
    } catch {}
  }

  const handleSelectTask = (task: AutomationTask) => {
    setSelectedTask(task)
    loadRuns(task.id)
  }

  const loadRuns = (id: string) => {
    fetchAutomationRuns(id).then(setRuns).catch(() => {})
  }

  const handleCreated = (task: AutomationTask) => {
    setTasks((prev) => [task, ...prev])
    setShowCreate(false)
  }

  return (
    <AppShell>
      <div className="flex h-full flex-col overflow-hidden">
        {/* Header */}
        <div className="shrink-0 border-b border-border/60 bg-white px-8 py-6">
          <div className="flex items-center justify-between">
            <div>
              <h1 className="text-2xl font-bold tracking-tight text-foreground">自动化</h1>
              <p className="mt-1 text-sm text-muted-foreground">
                创建定时任务，让智能体自动执行重复工作
              </p>
            </div>
            <Button onClick={() => setShowCreate(true)} className="gap-2">
              <Plus className="size-4" />
              创建任务
            </Button>
          </div>
        </div>

        {/* Body */}
        <div className="flex flex-1 overflow-hidden">
          {/* Left: Task List */}
          <div className="flex w-[420px] shrink-0 flex-col border-r border-border/40">
            <div className="flex-1 overflow-y-auto px-3 py-4">
              {loading ? (
                <div className="flex items-center justify-center py-20 text-sm text-muted-foreground">
                  加载中…
                </div>
              ) : tasks.length === 0 ? (
                <div className="flex flex-col items-center justify-center gap-4 py-20 text-muted-foreground">
                  <Clock className="size-12 text-muted-foreground/30" />
                  <div className="text-center">
                    <p className="text-sm font-medium">暂无自动化任务</p>
                    <p className="mt-1 text-xs">创建一个定时任务，让智能体自动工作</p>
                  </div>
                  <Button variant="outline" size="sm" onClick={() => setShowCreate(true)} className="gap-1.5">
                    <Plus className="size-3.5" />
                    创建第一个任务
                  </Button>
                </div>
              ) : (
                <div className="flex flex-col gap-2">
                  {tasks.map((task) => {
                    const isActive = task.status === "active"
                    const isSelected = selectedTask?.id === task.id
                    return (
                      <div
                        key={task.id}
                        onClick={() => handleSelectTask(task)}
                        className={`cursor-pointer rounded-xl border p-4 transition-colors ${
                          isSelected
                            ? "border-primary/30 bg-primary/4"
                            : "border-border/40 hover:border-border/70 bg-card"
                        }`}
                      >
                        <div className="flex items-start gap-3">
                          <div
                            className={`mt-0.5 flex size-9 shrink-0 items-center justify-center rounded-lg ${
                              isActive ? "bg-green-50" : "bg-gray-100"
                            }`}
                          >
                            {task.type === "conversation" ? (
                              <MessageSquare className={`size-4 ${isActive ? "text-green-600" : "text-gray-400"}`} />
                            ) : (
                              <Zap className={`size-4 ${isActive ? "text-green-600" : "text-gray-400"}`} />
                            )}
                          </div>
                          <div className="min-w-0 flex-1">
                            <div className="flex items-center gap-2">
                              <span className="truncate text-sm font-medium text-foreground">{task.name}</span>
                              <span
                                className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] font-medium ${
                                  isActive
                                    ? "bg-green-50 text-green-600"
                                    : "bg-gray-100 text-gray-500"
                                }`}
                              >
                                {isActive ? "运行中" : "已暂停"}
                              </span>
                            </div>
                            <p className="mt-1 truncate text-xs text-muted-foreground">{task.prompt}</p>
                            <div className="mt-2 flex items-center gap-3 text-[10px] text-muted-foreground/60">
                              <span className="flex items-center gap-1">
                                <RotateCcw className="size-3" />
                                {task.scheduleLabel}
                              </span>
                              <span>{task.totalRuns} 次执行</span>
                              {task.lastRunAt && (
                                <span>上次: {formatTime(task.lastRunAt)}</span>
                              )}
                            </div>
                          </div>
                          <ChevronRight className="mt-3 size-4 text-muted-foreground/30" />
                        </div>
                      </div>
                    )
                  })}
                </div>
              )}
            </div>
          </div>

          {/* Right: Detail / Create */}
          <div className="flex-1 overflow-y-auto">
            {showCreate ? (
              <CreateAutomationPanel
                onCreated={handleCreated}
                onCancel={() => setShowCreate(false)}
              />
            ) : selectedTask ? (
              <AutomationDetailPanel
                task={selectedTask}
                runs={runs}
                onToggle={() => handleToggle(selectedTask.id)}
                onDelete={() => handleDelete(selectedTask.id)}
                onTrigger={() => handleTrigger(selectedTask.id)}
                onBack={() => setSelectedTask(null)}
              />
            ) : (
              <div className="flex h-full items-center justify-center">
                <div className="flex flex-col items-center gap-3 text-muted-foreground/50">
                  <Clock className="size-10" />
                  <p className="text-sm">选择左侧任务查看详情</p>
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
    </AppShell>
  )
}

/* ─── Create Panel ──────────────────────────────────────────────── */

function CreateAutomationPanel({
  onCreated,
  onCancel,
}: {
  onCreated: (task: AutomationTask) => void
  onCancel: () => void
}) {
  const [name, setName] = useState("")
  const [prompt, setPrompt] = useState("")
  const [description, setDescription] = useState("")
  const [type, setType] = useState<string>("standalone")
  const [scheduleIdx, setScheduleIdx] = useState(0)
  const [submitting, setSubmitting] = useState(false)

  const handleSubmit = async () => {
    if (!name.trim() || !prompt.trim()) return
    setSubmitting(true)
    try {
      const preset = SCHEDULE_PRESETS[scheduleIdx]
      const task = await createAutomation({
        name: name.trim(),
        description: description.trim(),
        type,
        schedule: preset.schedule,
        scheduleLabel: preset.label,
        prompt: prompt.trim(),
      })
      onCreated(task)
    } catch {
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="px-8 py-8">
      <button
        onClick={onCancel}
        className="mb-6 flex items-center gap-1 text-xs text-muted-foreground hover:text-foreground transition-colors"
      >
        <ArrowLeft className="size-3" />
        返回
      </button>

      <h2 className="text-xl font-bold text-foreground">创建自动化任务</h2>
      <p className="mt-1 text-sm text-muted-foreground">安排定时任务，让智能体自动执行重复性工作</p>

      <div className="mt-8 space-y-6">
        {/* Name */}
        <div>
          <label className="mb-1.5 block text-sm font-medium text-foreground">任务名称</label>
          <input
            type="text"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="例如：每日健康数据同步"
            className="w-full rounded-lg border border-border/70 bg-card px-4 py-2.5 text-sm outline-none focus:border-primary transition-colors"
          />
        </div>

        {/* Type */}
        <div>
          <label className="mb-1.5 block text-sm font-medium text-foreground">任务类型</label>
          <div className="flex gap-3">
            {[
              { key: "standalone", label: "独立自动化", desc: "每次启动新会话运行", icon: Zap },
              { key: "conversation", label: "对话自动化", desc: "在同一个会话中持续运行", icon: MessageSquare },
            ].map((opt) => {
              const Icon = opt.icon
              const isActive = type === opt.key
              return (
                <button
                  key={opt.key}
                  onClick={() => setType(opt.key)}
                  className={`flex flex-1 items-center gap-3 rounded-xl border p-4 text-left transition-colors ${
                    isActive ? "border-primary/40 bg-primary/4" : "border-border/40 hover:border-border/70"
                  }`}
                >
                  <Icon className={`size-5 ${isActive ? "text-primary" : "text-muted-foreground"}`} />
                  <div>
                    <div className={`text-sm font-medium ${isActive ? "text-primary" : "text-foreground"}`}>
                      {opt.label}
                    </div>
                    <div className="text-xs text-muted-foreground">{opt.desc}</div>
                  </div>
                </button>
              )
            })}
          </div>
        </div>

        {/* Schedule */}
        <div>
          <label className="mb-1.5 block text-sm font-medium text-foreground">调度频率</label>
          <div className="flex flex-wrap gap-2">
            {SCHEDULE_PRESETS.map((preset, idx) => (
              <button
                key={idx}
                onClick={() => setScheduleIdx(idx)}
                className={`rounded-lg border px-4 py-2 text-sm transition-colors ${
                  scheduleIdx === idx
                    ? "border-primary/40 bg-primary/6 text-primary font-medium"
                    : "border-border/40 text-muted-foreground hover:border-border/70"
                }`}
              >
                {preset.label}
              </button>
            ))}
          </div>
        </div>

        {/* Description */}
        <div>
          <label className="mb-1.5 block text-sm font-medium text-foreground">描述（可选）</label>
          <input
            type="text"
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            placeholder="简要说明任务用途"
            className="w-full rounded-lg border border-border/70 bg-card px-4 py-2.5 text-sm outline-none focus:border-primary transition-colors"
          />
        </div>

        {/* Prompt */}
        <div>
          <label className="mb-1.5 block text-sm font-medium text-foreground">任务提示词</label>
          <textarea
            value={prompt}
            onChange={(e) => setPrompt(e.target.value)}
            placeholder="描述智能体每次执行时应该做什么，例如：&#10;&#10;检查最近 24 小时内的健康数据异常，如果发现异常则生成摘要报告。&#10;如果没有异常，则自动归档。"
            rows={5}
            className="w-full resize-none rounded-lg border border-border/70 bg-card px-4 py-2.5 text-sm outline-none focus:border-primary transition-colors"
          />
          <p className="mt-1 text-xs text-muted-foreground">
            描述智能体每次被唤醒时应该做什么，以及如何判断是否有重要内容需要报告
          </p>
        </div>

        {/* Submit */}
        <div className="flex justify-end gap-3 pt-4">
          <Button variant="outline" onClick={onCancel}>
            取消
          </Button>
          <Button onClick={handleSubmit} disabled={!name.trim() || !prompt.trim() || submitting}>
            {submitting ? "创建中…" : "创建任务"}
          </Button>
        </div>
      </div>
    </div>
  )
}

/* ─── Detail Panel ──────────────────────────────────────────────── */

function AutomationDetailPanel({
  task,
  runs,
  onToggle,
  onDelete,
  onTrigger,
  onBack,
}: {
  task: AutomationTask
  runs: AutomationRun[]
  onToggle: () => void
  onDelete: () => void
  onTrigger: () => void
  onBack: () => void
}) {
  const isActive = task.status === "active"

  return (
    <div className="px-8 py-8">
      <button
        onClick={onBack}
        className="mb-6 flex items-center gap-1 text-xs text-muted-foreground hover:text-foreground transition-colors"
      >
        <ArrowLeft className="size-3" />
        返回列表
      </button>

      {/* Header */}
      <div className="flex items-start justify-between">
        <div className="flex items-start gap-4">
          <div className={`flex size-14 shrink-0 items-center justify-center rounded-2xl ${isActive ? "bg-green-50" : "bg-gray-100"}`}>
            {task.type === "conversation" ? (
              <MessageSquare className={`size-6 ${isActive ? "text-green-600" : "text-gray-400"}`} />
            ) : (
              <Zap className={`size-6 ${isActive ? "text-green-600" : "text-gray-400"}`} />
            )}
          </div>
          <div>
            <div className="flex items-center gap-3">
              <h2 className="text-xl font-bold text-foreground">{task.name}</h2>
              <span
                className={`rounded-full px-2.5 py-0.5 text-xs font-medium ${
                  isActive ? "bg-green-50 text-green-600" : "bg-gray-100 text-gray-500"
                }`}
              >
                {isActive ? "运行中" : "已暂停"}
              </span>
            </div>
            <p className="mt-1 text-sm text-muted-foreground">{task.description || "无描述"}</p>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <Button variant="outline" size="sm" onClick={onTrigger} className="gap-1.5">
            <Play className="size-3.5" />
            立即执行
          </Button>
          <Button variant="outline" size="sm" onClick={onToggle} className="gap-1.5">
            {isActive ? <Pause className="size-3.5" /> : <Play className="size-3.5" />}
            {isActive ? "暂停" : "启用"}
          </Button>
          <Button variant="outline" size="sm" onClick={onDelete} className="gap-1.5 text-destructive hover:text-destructive">
            <Trash2 className="size-3.5" />
          </Button>
        </div>
      </div>

      {/* Stats */}
      <div className="mt-8 grid grid-cols-4 gap-4">
        <StatCard label="调度频率" value={task.scheduleLabel} />
        <StatCard label="任务类型" value={task.type === "conversation" ? "对话自动化" : "独立自动化"} />
        <StatCard label="总执行次数" value={String(task.totalRuns)} />
        <StatCard
          label="成功率"
          value={task.totalRuns > 0 ? `${Math.round((task.successRuns / task.totalRuns) * 100)}%` : "—"}
        />
      </div>

      {/* Prompt */}
      <div className="mt-8">
        <h3 className="mb-3 text-sm font-semibold text-foreground">任务提示词</h3>
        <div className="rounded-xl border border-border/50 bg-muted/20 p-5">
          <p className="whitespace-pre-wrap text-sm leading-relaxed text-foreground/80">{task.prompt}</p>
        </div>
      </div>

      {/* Run History */}
      <div className="mt-8">
        <h3 className="mb-3 text-sm font-semibold text-foreground">运行记录</h3>
        {runs.length === 0 ? (
          <div className="rounded-xl border border-dashed border-border/50 py-10 text-center text-sm text-muted-foreground">
            暂无运行记录
          </div>
        ) : (
          <div className="space-y-2">
            {runs.map((run) => {
              const statusConfig = {
                running: { icon: Loader2, color: "text-blue-500", bg: "bg-blue-50", label: "运行中", spin: true },
                completed: { icon: CheckCircle2, color: "text-green-600", bg: "bg-green-50", label: "已完成", spin: false },
                failed: { icon: XCircle, color: "text-red-500", bg: "bg-red-50", label: "失败", spin: false },
              }[run.status] || { icon: Loader2, color: "text-gray-400", bg: "bg-gray-50", label: run.status, spin: false }
              const StatusIcon = statusConfig.icon
              return (
                <div
                  key={run.id}
                  className="flex items-center gap-3 rounded-lg border border-border/40 bg-card px-4 py-3"
                >
                  <div className={`flex size-7 items-center justify-center rounded-full ${statusConfig.bg}`}>
                    <StatusIcon className={`size-3.5 ${statusConfig.color} ${statusConfig.spin ? "animate-spin" : ""}`} />
                  </div>
                  <div className="flex-1">
                    <div className="flex items-center gap-2">
                      <span className={`text-xs font-medium ${statusConfig.color}`}>{statusConfig.label}</span>
                      <span className="text-xs text-muted-foreground">{formatTime(run.startedAt)}</span>
                    </div>
                    {run.result && <p className="mt-0.5 text-xs text-muted-foreground">{run.result}</p>}
                  </div>
                </div>
              )
            })}
          </div>
        )}
      </div>
    </div>
  )
}

function StatCard({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-xl border border-border/40 bg-card p-4">
      <div className="text-xs text-muted-foreground">{label}</div>
      <div className="mt-1 text-sm font-semibold text-foreground">{value}</div>
    </div>
  )
}

function formatTime(iso: string | null): string {
  if (!iso) return "—"
  try {
    const d = new Date(iso)
    return `${d.getMonth() + 1}/${d.getDate()} ${String(d.getHours()).padStart(2, "0")}:${String(d.getMinutes()).padStart(2, "0")}`
  } catch {
    return iso
  }
}

export { AutomationPage }

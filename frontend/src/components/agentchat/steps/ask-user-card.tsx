import { useState, useMemo } from "react"
import {
  MessageCircleQuestionIcon,
  CheckCircle2Icon,
  LoaderCircleIcon,
  CalendarIcon,
  LinkIcon,
  ChevronDownIcon,
  ClipboardListIcon,
} from "lucide-react"
import { format } from "date-fns"
import { zhCN } from "date-fns/locale"

import { cn } from "@/lib/utils"
import { Input } from "@/components/ui/input"
import { RadioGroup, RadioGroupItem } from "@/components/ui/radio-group"
import { Popover, PopoverContent, PopoverTrigger } from "@/components/ui/popover"
import { Calendar } from "@/components/ui/calendar"
import type { ToolCallStep } from "@/lib/agui/types"

// ─── 类型定义 ─────────────────────────────────────────────────────────────────

type InteractiveType = "text" | "select" | "multiSelect" | "dateTime" | "url"
type DateTimeType = "date" | "time" | "datetime"
type FieldType = "text" | "number" | "select" | "multiSelect" | "dateTime" | "url"

interface SelectOption {
  label: string
  value: string
}

/** fields 数组中单个字段的 schema */
interface FieldDef {
  name: string
  label: string
  type?: FieldType
  placeholder?: string
  unit?: string
  required?: boolean
  options?: SelectOption[]
  date_time_type?: DateTimeType
  default_value?: string
}

interface AskUserArgs {
  question: string
  interactive_type?: InteractiveType
  options?: SelectOption[]
  date_time_type?: DateTimeType
  default_value?: string
  fields?: FieldDef[]
}

// ─── 解析工具 ─────────────────────────────────────────────────────────────────

function parseArgs(raw: string): AskUserArgs | null {
  try {
    return JSON.parse(raw) as AskUserArgs
  } catch {
    return null
  }
}

function parseResult(raw: string | undefined): string | string[] | Record<string, unknown> | null {
  if (!raw) return null
  try {
    const obj = JSON.parse(raw)
    if (typeof obj === "string") return obj
    if (Array.isArray(obj)) return obj as string[]
    return obj as Record<string, unknown>
  } catch {
    return raw
  }
}

// ─── 主组件 ───────────────────────────────────────────────────────────────────

interface AskUserCardProps {
  step: ToolCallStep
  /** 提交工具调用结果：(toolCallId, content) => void */
  onSubmit?: (toolCallId: string, content: string) => void
}

function AskUserCard({ step, onSubmit }: AskUserCardProps) {
  const isStreaming = step.status === "streaming"
  const args = useMemo(() => parseArgs(step.args), [step.args])

  // 优先用 step.result（历史加载），其次用本地提交结果（实时提交后立即切换）
  const persistedResult = parseResult(step.result)
  const [localResult, setLocalResult] = useState<string | string[] | Record<string, unknown> | null>(null)
  const answered = persistedResult ?? localResult

  if (isStreaming || !args) {
    return <AskUserSkeleton isStreaming={isStreaming} />
  }

  if (answered !== null) {
    return <AskUserAnswered args={args} result={answered} />
  }

  const handleSubmit = (value: string | Record<string, unknown>) => {
    const content = typeof value === "string" ? value : JSON.stringify(value)
    // 本地立即切换到已回答态，保持与历史加载风格一致
    setLocalResult(typeof value === "string" ? parseResult(value) ?? value : value)
    onSubmit?.(step.id, content)
  }

  // fields 模式：多字段表单
  if (args.fields && args.fields.length > 0) {
    return <FieldsFormCard args={args} onSubmit={handleSubmit} />
  }

  // 单问题模式
  return <AskUserInteractive args={args} onSubmit={handleSubmit} />
}

// ─── 骨架占位 ─────────────────────────────────────────────────────────────────

function AskUserSkeleton({ isStreaming }: { isStreaming: boolean }) {
  return (
    <div className="flex flex-col gap-3 rounded-xl border border-[#BCD5FF] bg-[#EEF4FF] px-4 py-3.5">
      <div className="flex items-center gap-2">
        <LoaderCircleIcon className="size-4 animate-spin text-[#3E7FEE] shrink-0" />
        <span className="text-sm font-medium text-[#3E7FEE]">
          {isStreaming ? "正在生成问题…" : "加载中…"}
        </span>
      </div>
      <div className="flex flex-col gap-2">
        <div className="h-4 w-3/4 animate-pulse rounded bg-[#BCD5FF]/60" />
        <div className="h-8 w-full animate-pulse rounded-lg bg-[#BCD5FF]/40" />
      </div>
    </div>
  )
}

// ─── 已回答摘要 ───────────────────────────────────────────────────────────────

function AskUserAnswered({
  args,
  result,
}: {
  args: AskUserArgs
  result: string | string[] | Record<string, unknown>
}) {
  const isFields = !!(args.fields && args.fields.length > 0)
  const type = args.interactive_type ?? "text"
  const hasOptions = !!(args.options && args.options.length > 0)

  // 将 result 规范化为选中值集合（用于 select / multiSelect 高亮）
  const selectedValues = useMemo<Set<string>>(() => {
    if (Array.isArray(result)) return new Set(result as string[])
    if (typeof result === "string") return new Set([result])
    return new Set()
  }, [result])

  return (
    <div className="flex flex-col gap-2 rounded-xl border border-[#C1CAD9] bg-[#F3F6FC] px-4 py-3.5">
      {/* 标题行 */}
      <div className="flex items-center gap-2">
        <CheckCircle2Icon className="size-4 text-[#3BB15A] shrink-0" />
        <span className="text-xs font-medium text-[#748094]">已回答</span>
      </div>

      {/* 问题 */}
      <p className="text-sm text-[#505B6E] leading-relaxed">{args.question}</p>

      {/* 多字段表单：逐行展示 label + 已选值 */}
      {isFields && typeof result === "object" && !Array.isArray(result) ? (
        <div className="flex flex-col gap-1.5 rounded-lg border border-[#E7ECF5] bg-white px-3 py-2.5">
          {args.fields!.map((f) => {
            const val = (result as Record<string, unknown>)[f.name]
            const display = resolveFieldLabel(val, f.options)
            return (
              <div key={f.name} className="flex items-baseline gap-2 text-sm">
                <span className="shrink-0 text-[#748094]">{f.label}：</span>
                <span className="text-[#232833] break-words">
                  {display}
                  {f.unit && <span className="ml-0.5 text-xs text-[#748094]">{f.unit}</span>}
                </span>
              </div>
            )
          })}
        </div>

      ) : (type === "select" || type === "multiSelect") && hasOptions ? (
        // 单选 / 多选：展示全部选项，高亮已选
        <div className="flex flex-wrap gap-2">
          {args.options!.map((opt) => {
            const isSelected = selectedValues.has(opt.value)
            return (
              <span
                key={opt.value}
                className={cn(
                  "flex items-center gap-1.5 rounded-2xl border px-3 py-1 text-sm",
                  isSelected
                    ? "border-[#3BB15A] bg-[#3BB15A]/10 text-[#3BB15A] font-medium"
                    : "border-[#E7ECF5] bg-white text-[#C1CAD9]"
                )}
              >
                {isSelected && (
                  <svg className="size-3 shrink-0" viewBox="0 0 12 12" fill="none">
                    <path d="M2 6l3 3 5-5" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" />
                  </svg>
                )}
                {opt.label}
              </span>
            )
          })}
        </div>

      ) : (
        // 文本 / 日期 / URL：直接展示值
        <div className="rounded-lg border border-[#E7ECF5] bg-white px-3 py-2">
          <p className="text-sm text-[#232833] break-words">
            {Array.isArray(result) ? result.join("、") : String(result)}
          </p>
        </div>
      )}
    </div>
  )
}

/** 将字段值映射为可读 label（多字段表单用） */
function resolveFieldLabel(value: unknown, options?: SelectOption[]): string {
  if (!options || options.length === 0) {
    return Array.isArray(value) ? (value as string[]).join("、") : String(value ?? "—")
  }
  const optMap = new Map(options.map((o) => [o.value, o.label]))
  if (Array.isArray(value)) {
    return (value as string[]).map((v) => optMap.get(v) ?? v).join("、")
  }
  return optMap.get(String(value)) ?? String(value ?? "—")
}

// ─── 单问题交互 UI ────────────────────────────────────────────────────────────

function AskUserInteractive({
  args,
  onSubmit,
}: {
  args: AskUserArgs
  onSubmit: (value: string) => void
}) {
  const type = args.interactive_type ?? "text"

  return (
    <div className="flex flex-col gap-3 rounded-xl border border-[#BCD5FF] bg-[#EEF4FF] px-4 py-3.5">
      <div className="flex items-center gap-2">
        <MessageCircleQuestionIcon className="size-4 text-[#3E7FEE] shrink-0" />
        <span className="text-xs font-medium text-[#3E7FEE]">需要您的回答</span>
      </div>
      <p className="text-sm font-medium text-[#232833] leading-relaxed">{args.question}</p>
      <div className="flex flex-col gap-2">
        {type === "text" && <TextInput defaultValue={args.default_value} onSubmit={onSubmit} />}
        {type === "select" && <SelectInput options={args.options ?? []} onSubmit={onSubmit} />}
        {type === "multiSelect" && <MultiSelectInput options={args.options ?? []} onSubmit={onSubmit} />}
        {type === "dateTime" && (
          <DateTimeInput dateTimeType={args.date_time_type ?? "date"} defaultValue={args.default_value} onSubmit={onSubmit} />
        )}
        {type === "url" && <UrlInput options={args.options} onSubmit={onSubmit} />}
      </div>
    </div>
  )
}

// ─── 多字段表单 ───────────────────────────────────────────────────────────────

type FieldValues = Record<string, string | string[]>

function FieldsFormCard({
  args,
  onSubmit,
}: {
  args: AskUserArgs
  onSubmit: (value: Record<string, unknown>) => void
}) {
  const fields = args.fields!

  // 初始化：每个字段取 default_value 或空值
  const [values, setValues] = useState<FieldValues>(() => {
    const init: FieldValues = {}
    for (const f of fields) {
      const t = f.type ?? "text"
      init[f.name] = t === "multiSelect" ? [] : (f.default_value ?? "")
    }
    return init
  })
  const [submitted, setSubmitted] = useState(false)

  const setField = (name: string, val: string | string[]) => {
    setValues((prev) => ({ ...prev, [name]: val }))
  }

  // 校验：required 字段（默认 true）必须有值
  const isValid = fields.every((f) => {
    if (f.required === false) return true
    const v = values[f.name]
    return Array.isArray(v) ? v.length > 0 : String(v).trim() !== ""
  })

  const handleSubmit = () => {
    if (!isValid || submitted) return
    setSubmitted(true)
    onSubmit(values)
  }

  return (
    <div className="flex flex-col gap-3 rounded-xl border border-[#BCD5FF] bg-[#EEF4FF] px-4 py-3.5">
      {/* 标题行 */}
      <div className="flex items-center gap-2">
        <ClipboardListIcon className="size-4 text-[#3E7FEE] shrink-0" />
        <span className="text-xs font-medium text-[#3E7FEE]">请填写以下信息</span>
      </div>

      {/* 引导语 */}
      <p className="text-sm font-medium text-[#232833] leading-relaxed">{args.question}</p>

      {/* 字段列表 */}
      <div className="flex flex-col gap-3">
        {fields.map((f) => (
          <FieldRow
            key={f.name}
            field={f}
            value={values[f.name]}
            onChange={(val) => setField(f.name, val)}
            disabled={submitted}
          />
        ))}
      </div>

      {/* 提交 */}
      <SubmitButton disabled={!isValid || submitted} submitted={submitted} onClick={handleSubmit} />
    </div>
  )
}

// ─── 单个字段行（label + 输入控件） ──────────────────────────────────────────

function FieldRow({
  field,
  value,
  onChange,
  disabled,
}: {
  field: FieldDef
  value: string | string[]
  onChange: (val: string | string[]) => void
  disabled?: boolean
}) {
  const type = field.type ?? "text"
  const isRequired = field.required !== false

  return (
    <div className="flex flex-col gap-1.5">
      {/* label */}
      <div className="flex items-center gap-1">
        <span className="text-xs font-medium text-[#505B6E]">{field.label}</span>
        {isRequired && <span className="text-xs text-[#E54850]">*</span>}
        {field.unit && (
          <span className="ml-auto text-xs text-[#748094]">单位：{field.unit}</span>
        )}
      </div>

      {/* 控件 */}
      {(type === "text" || type === "number") && (
        <Input
          type={type === "number" ? "number" : "text"}
          value={value as string}
          onChange={(e) => onChange(e.target.value)}
          placeholder={field.placeholder ?? `请输入${field.label}`}
          disabled={disabled}
          className="h-8 border-[#C1CAD9] bg-white text-sm text-[#505B6E] placeholder:text-[#748094] focus-visible:border-[#3E7FEE] disabled:opacity-60"
        />
      )}

      {type === "select" && (
        <FieldSelectInput
          options={field.options ?? []}
          value={value as string}
          onChange={onChange}
          disabled={disabled}
        />
      )}

      {type === "multiSelect" && (
        <FieldMultiSelectInput
          options={field.options ?? []}
          value={value as string[]}
          onChange={onChange}
          disabled={disabled}
        />
      )}

      {type === "dateTime" && (
        <FieldDateTimeInput
          dateTimeType={field.date_time_type ?? "date"}
          value={value as string}
          onChange={onChange}
          disabled={disabled}
        />
      )}

      {type === "url" && (
        <FieldUrlInput
          options={field.options}
          value={value as string}
          onChange={onChange}
          disabled={disabled}
        />
      )}
    </div>
  )
}

// ─── 字段级受控控件 ───────────────────────────────────────────────────────────

function FieldSelectInput({
  options,
  value,
  onChange,
  disabled,
}: {
  options: SelectOption[]
  value: string
  onChange: (v: string | string[]) => void
  disabled?: boolean
}) {
  return (
    <RadioGroup value={value} onValueChange={disabled ? undefined : onChange} className="flex flex-wrap gap-2">
      {options.map((opt) => (
        <label
          key={opt.value}
          className={cn(
            "flex cursor-pointer items-center gap-2 rounded-lg border px-3 py-1.5 text-sm transition-colors",
            disabled && "pointer-events-none opacity-60",
            value === opt.value
              ? "border-[#3E7FEE] bg-white text-[#232833]"
              : "border-[#C1CAD9] bg-white/70 text-[#505B6E] hover:border-[#98BEFF] hover:bg-white"
          )}
        >
          <RadioGroupItem value={opt.value} className="shrink-0" disabled={disabled} />
          <span>{opt.label}</span>
        </label>
      ))}
    </RadioGroup>
  )
}

function FieldMultiSelectInput({
  options,
  value,
  onChange,
  disabled,
}: {
  options: SelectOption[]
  value: string[]
  onChange: (v: string | string[]) => void
  disabled?: boolean
}) {
  const toggle = (v: string) => {
    if (disabled) return
    const next = value.includes(v) ? value.filter((x) => x !== v) : [...value, v]
    onChange(next)
  }

  return (
    <div className="flex flex-wrap gap-2">
      {options.map((opt) => {
        const checked = value.includes(opt.value)
        return (
          <button
            key={opt.value}
            type="button"
            onClick={() => toggle(opt.value)}
            disabled={disabled}
            className={cn(
              "flex items-center gap-1.5 rounded-2xl border px-3 py-1.5 text-sm transition-colors disabled:opacity-60",
              checked
                ? "border-[#3E7FEE] bg-[#3E7FEE] text-white"
                : "border-[#C1CAD9] bg-white/70 text-[#505B6E] hover:border-[#98BEFF] hover:bg-white"
            )}
          >
            {checked && (
              <svg className="size-3 shrink-0" viewBox="0 0 12 12" fill="none">
                <path d="M2 6l3 3 5-5" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
              </svg>
            )}
            <span>{opt.label}</span>
          </button>
        )
      })}
    </div>
  )
}

function FieldDateTimeInput({
  dateTimeType,
  value,
  onChange,
  disabled,
}: {
  dateTimeType: DateTimeType
  value: string
  onChange: (v: string | string[]) => void
  disabled?: boolean
}) {
  const [open, setOpen] = useState(false)
  const showDate = dateTimeType === "date" || dateTimeType === "datetime"
  const showTime = dateTimeType === "time" || dateTimeType === "datetime"

  const date = useMemo(() => {
    if (!value) return undefined
    const d = new Date(value)
    return isNaN(d.getTime()) ? undefined : d
  }, [value])

  const timeStr = value?.slice(11, 16) ?? ""

  const displayLabel = useMemo(() => {
    if (dateTimeType === "date") return date ? format(date, "yyyy年MM月dd日", { locale: zhCN }) : "选择日期"
    if (dateTimeType === "time") return timeStr || "选择时间"
    const dp = date ? format(date, "yyyy-MM-dd") : ""
    return dp && timeStr ? `${dp} ${timeStr}` : "选择日期时间"
  }, [date, timeStr, dateTimeType])

  const currentYear = new Date().getFullYear()
  const startMonth = new Date(currentYear - 80, 0)
  const endMonth = new Date(currentYear + 10, 11)

  const handleDateSelect = (d: Date | undefined) => {
    if (!d) return
    const dp = format(d, "yyyy-MM-dd")
    onChange(showTime ? `${dp}T${timeStr || "00:00"}` : dp)
    if (dateTimeType === "date") setOpen(false)
  }

  const handleTimeChange = (t: string) => {
    const dp = date ? format(date, "yyyy-MM-dd") : ""
    onChange(dp ? `${dp}T${t}` : t)
  }

  return (
    <Popover open={open} onOpenChange={disabled ? undefined : setOpen}>
      <PopoverTrigger asChild>
        <button
          type="button"
          disabled={disabled}
          className={cn(
            "flex h-8 w-full items-center gap-2 rounded-lg border px-3 text-sm transition-colors disabled:opacity-60",
            value
              ? "border-[#3E7FEE] bg-white text-[#232833]"
              : "border-[#C1CAD9] bg-white text-[#748094] hover:border-[#98BEFF]"
          )}
        >
          <CalendarIcon className="size-3.5 shrink-0 text-[#748094]" />
          <span className="flex-1 text-left">{displayLabel}</span>
          <ChevronDownIcon className="size-3.5 shrink-0 text-[#748094]" />
        </button>
      </PopoverTrigger>
      <PopoverContent className="w-auto p-0" align="start">
        <div className="flex flex-col">
          {showDate && (
            <Calendar
              mode="single"
              selected={date}
              onSelect={handleDateSelect}
              locale={zhCN}
              captionLayout="dropdown"
              startMonth={startMonth}
              endMonth={endMonth}
            />
          )}
          {showTime && (
            <div className="flex items-center gap-2 border-t border-[#E7ECF5] px-3 py-2">
              <span className="text-xs text-[#748094]">时间</span>
              <input
                type="time"
                value={timeStr}
                onChange={(e) => handleTimeChange(e.target.value)}
                className="h-7 flex-1 rounded border border-[#C1CAD9] px-2 text-sm text-[#505B6E] outline-none focus:border-[#3E7FEE]"
              />
            </div>
          )}
        </div>
      </PopoverContent>
    </Popover>
  )
}

function FieldUrlInput({
  options,
  value,
  onChange,
  disabled,
}: {
  options?: SelectOption[]
  value: string
  onChange: (v: string | string[]) => void
  disabled?: boolean
}) {
  if (options && options.length > 0) {
    return (
      <div className="flex flex-col gap-1.5">
        {options.map((opt) => (
          <a
            key={opt.value}
            href={opt.value}
            target="_blank"
            rel="noopener noreferrer"
            className="flex items-center gap-2 rounded-lg border border-[#C1CAD9] bg-white px-3 py-2 text-sm text-[#3E7FEE] transition-colors hover:border-[#3E7FEE] hover:bg-[#EEF4FF]"
          >
            <LinkIcon className="size-3.5 shrink-0" />
            <span className="flex-1 truncate">{opt.label}</span>
          </a>
        ))}
      </div>
    )
  }
  return (
    <div className="relative">
      <LinkIcon className="absolute left-2.5 top-1/2 size-3.5 -translate-y-1/2 text-[#748094]" />
      <Input
        type="url"
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder="https://…"
        disabled={disabled}
        className="h-8 border-[#C1CAD9] bg-white pl-8 text-sm text-[#505B6E] placeholder:text-[#748094] focus-visible:border-[#3E7FEE] disabled:opacity-60"
      />
    </div>
  )
}

// ─── 单问题模式的独立状态控件（保持原有行为） ─────────────────────────────────

function TextInput({
  defaultValue,
  onSubmit,
}: {
  defaultValue?: string
  onSubmit: (value: string) => void
}) {
  const [value, setValue] = useState(defaultValue ?? "")
  const [submitted, setSubmitted] = useState(false)

  const handleSubmit = () => {
    if (!value.trim() || submitted) return
    setSubmitted(true)
    onSubmit(value.trim())
  }

  return (
    <div className="flex gap-2">
      <Input
        value={value}
        onChange={(e) => setValue(e.target.value)}
        onKeyDown={(e) => { if (e.key === "Enter" && !e.shiftKey) handleSubmit() }}
        placeholder="请输入您的回答…"
        disabled={submitted}
        className="h-8 flex-1 border-[#C1CAD9] bg-white text-sm text-[#505B6E] placeholder:text-[#748094] focus-visible:border-[#3E7FEE] disabled:opacity-60"
      />
      <SubmitButton disabled={!value.trim() || submitted} submitted={submitted} onClick={handleSubmit} />
    </div>
  )
}

function SelectInput({
  options,
  onSubmit,
}: {
  options: SelectOption[]
  onSubmit: (value: string) => void
}) {
  const [selected, setSelected] = useState<string | null>(null)
  const [submitted, setSubmitted] = useState(false)

  const handleSubmit = () => {
    if (!selected || submitted) return
    setSubmitted(true)
    onSubmit(selected)
  }

  return (
    <div className="flex flex-col gap-2">
      <RadioGroup
        value={selected ?? ""}
        onValueChange={submitted ? undefined : setSelected}
        className="gap-1.5"
      >
        {options.map((opt) => (
          <label
            key={opt.value}
            className={cn(
              "flex cursor-pointer items-center gap-2.5 rounded-lg border px-3 py-2 text-sm transition-colors",
              submitted && "pointer-events-none opacity-60",
              selected === opt.value
                ? "border-[#3E7FEE] bg-white text-[#232833]"
                : "border-[#C1CAD9] bg-white/70 text-[#505B6E] hover:border-[#98BEFF] hover:bg-white"
            )}
          >
            <RadioGroupItem value={opt.value} className="shrink-0" disabled={submitted} />
            <span>{opt.label}</span>
          </label>
        ))}
      </RadioGroup>
      <SubmitButton disabled={!selected || submitted} submitted={submitted} onClick={handleSubmit} />
    </div>
  )
}

function MultiSelectInput({
  options,
  onSubmit,
}: {
  options: SelectOption[]
  onSubmit: (value: string) => void
}) {
  const [selected, setSelected] = useState<Set<string>>(new Set())
  const [submitted, setSubmitted] = useState(false)

  const toggle = (v: string) => {
    if (submitted) return
    setSelected((prev) => {
      const next = new Set(prev)
      if (next.has(v)) { next.delete(v) } else { next.add(v) }
      return next
    })
  }

  const handleSubmit = () => {
    if (selected.size === 0 || submitted) return
    setSubmitted(true)
    onSubmit(JSON.stringify([...selected]))
  }

  return (
    <div className="flex flex-col gap-2">
      <div className="flex flex-wrap gap-2">
        {options.map((opt) => {
          const checked = selected.has(opt.value)
          return (
            <button
              key={opt.value}
              type="button"
              onClick={() => toggle(opt.value)}
              disabled={submitted}
              className={cn(
                "flex items-center gap-1.5 rounded-2xl border px-3 py-1.5 text-sm transition-colors disabled:opacity-60",
                checked
                  ? "border-[#3E7FEE] bg-[#3E7FEE] text-white"
                  : "border-[#C1CAD9] bg-white/70 text-[#505B6E] hover:border-[#98BEFF] hover:bg-white"
              )}
            >
              {checked && (
                <svg className="size-3 shrink-0" viewBox="0 0 12 12" fill="none">
                  <path d="M2 6l3 3 5-5" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
                </svg>
              )}
              <span>{opt.label}</span>
            </button>
          )
        })}
      </div>
      <SubmitButton disabled={selected.size === 0 || submitted} submitted={submitted} onClick={handleSubmit} />
    </div>
  )
}

function DateTimeInput({
  dateTimeType,
  defaultValue,
  onSubmit,
}: {
  dateTimeType: DateTimeType
  defaultValue?: string
  onSubmit: (value: string) => void
}) {
  const [date, setDate] = useState<Date | undefined>(
    defaultValue ? new Date(defaultValue) : undefined
  )
  const [timeValue, setTimeValue] = useState(defaultValue ? defaultValue.slice(11, 16) : "")
  const [open, setOpen] = useState(false)
  const [submitted, setSubmitted] = useState(false)

  const showDate = dateTimeType === "date" || dateTimeType === "datetime"
  const showTime = dateTimeType === "time" || dateTimeType === "datetime"

  const displayLabel = useMemo(() => {
    if (dateTimeType === "date") return date ? format(date, "yyyy年MM月dd日", { locale: zhCN }) : "选择日期"
    if (dateTimeType === "time") return timeValue || "选择时间"
    const dp = date ? format(date, "yyyy-MM-dd") : ""
    return dp && timeValue ? `${dp} ${timeValue}` : "选择日期时间"
  }, [date, timeValue, dateTimeType])

  const hasValue = showDate ? !!date : !!timeValue
  const currentYear = new Date().getFullYear()
  const startMonth = new Date(currentYear - 80, 0)
  const endMonth = new Date(currentYear + 10, 11)

  const handleSubmit = () => {
    if (!hasValue || submitted) return
    setSubmitted(true)
    const dp = date ? format(date, "yyyy-MM-dd") : ""
    const value = showDate && showTime ? `${dp}T${timeValue}` : showDate ? dp : timeValue
    onSubmit(value)
  }

  return (
    <div className="flex gap-2">
      <Popover open={open} onOpenChange={submitted ? undefined : setOpen}>
        <PopoverTrigger asChild>
          <button
            type="button"
            disabled={submitted}
            className={cn(
              "flex h-8 flex-1 items-center gap-2 rounded-lg border px-3 text-sm transition-colors disabled:opacity-60",
              hasValue
                ? "border-[#3E7FEE] bg-white text-[#232833]"
                : "border-[#C1CAD9] bg-white text-[#748094] hover:border-[#98BEFF]"
            )}
          >
            <CalendarIcon className="size-3.5 shrink-0 text-[#748094]" />
            <span className="flex-1 text-left">{displayLabel}</span>
            <ChevronDownIcon className="size-3.5 shrink-0 text-[#748094]" />
          </button>
        </PopoverTrigger>
        <PopoverContent className="w-auto p-0" align="start">
          <div className="flex flex-col">
            {showDate && (
              <Calendar
                mode="single"
                selected={date}
                onSelect={(d) => { setDate(d); if (dateTimeType === "date") setOpen(false) }}
                locale={zhCN}
                captionLayout="dropdown"
                startMonth={startMonth}
                endMonth={endMonth}
              />
            )}
            {showTime && (
              <div className="flex items-center gap-2 border-t border-[#E7ECF5] px-3 py-2">
                <span className="text-xs text-[#748094]">时间</span>
                <input
                  type="time"
                  value={timeValue}
                  onChange={(e) => setTimeValue(e.target.value)}
                  className="h-7 flex-1 rounded border border-[#C1CAD9] px-2 text-sm text-[#505B6E] outline-none focus:border-[#3E7FEE]"
                />
              </div>
            )}
          </div>
        </PopoverContent>
      </Popover>
      <SubmitButton disabled={!hasValue || submitted} submitted={submitted} onClick={handleSubmit} />
    </div>
  )
}

function UrlInput({
  options,
  onSubmit,
}: {
  options?: SelectOption[]
  onSubmit: (value: string) => void
}) {
  const [value, setValue] = useState("")
  const [submitted, setSubmitted] = useState(false)

  const handleSubmit = () => {
    if (!value.trim() || submitted) return
    setSubmitted(true)
    onSubmit(value.trim())
  }

  if (options && options.length > 0) {
    return (
      <div className="flex flex-col gap-1.5">
        {options.map((opt) => (
          <a
            key={opt.value}
            href={opt.value}
            target="_blank"
            rel="noopener noreferrer"
            className="flex items-center gap-2 rounded-lg border border-[#C1CAD9] bg-white px-3 py-2 text-sm text-[#3E7FEE] transition-colors hover:border-[#3E7FEE] hover:bg-[#EEF4FF]"
          >
            <LinkIcon className="size-3.5 shrink-0" />
            <span className="flex-1 truncate">{opt.label}</span>
            <span className="text-xs text-[#748094] truncate max-w-[120px]">{opt.value}</span>
          </a>
        ))}
      </div>
    )
  }
  return (
    <div className="flex gap-2">
      <div className="relative flex-1">
        <LinkIcon className="absolute left-2.5 top-1/2 size-3.5 -translate-y-1/2 text-[#748094]" />
        <Input
          type="url"
          value={value}
          onChange={(e) => setValue(e.target.value)}
          placeholder="https://…"
          disabled={submitted}
          className="h-8 border-[#C1CAD9] bg-white pl-8 text-sm text-[#505B6E] placeholder:text-[#748094] focus-visible:border-[#3E7FEE] disabled:opacity-60"
        />
      </div>
      <SubmitButton disabled={!value.trim() || submitted} submitted={submitted} onClick={handleSubmit} />
    </div>
  )
}

// ─── 提交按钮 ─────────────────────────────────────────────────────────────────

function SubmitButton({
  disabled,
  submitted,
  onClick,
}: {
  disabled: boolean
  submitted?: boolean
  onClick?: () => void
}) {
  return (
    <button
      type="button"
      disabled={disabled}
      onClick={onClick}
      className={cn(
        "h-8 shrink-0 rounded-2xl px-4 text-sm font-medium text-white transition-colors",
        disabled ? "cursor-not-allowed bg-[#C1CAD9]" : "bg-[#3E7FEE] hover:bg-[#145EDE]"
      )}
    >
      {submitted ? "已提交" : "提交"}
    </button>
  )
}

export { AskUserCard }

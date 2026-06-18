import { useState, useCallback, useEffect } from "react"
import {
  FileCodeIcon,
  FileIcon,
  CodeIcon,
  EyeIcon,
  CopyIcon,
  CheckIcon,
  MaximizeIcon,
  Minimize2Icon,
  Maximize2Icon,
  XIcon,
} from "lucide-react"
import { createPortal } from "react-dom"
import { Button } from "@/components/ui/button"
import { cn } from "@/lib/utils"

// ─── 语言元信息 ───────────────────────────────────────────────────────────────

interface LangMeta {
  label: string
  ext: string
  canPreview: boolean
  color: string
}

const LANG_META: Record<string, LangMeta> = {
  html:       { label: "HTML",       ext: "html", canPreview: true,  color: "#e34c26" },
  htm:        { label: "HTML",       ext: "html", canPreview: true,  color: "#e34c26" },
  css:        { label: "CSS",        ext: "css",  canPreview: false, color: "#264de4" },
  js:         { label: "JavaScript", ext: "js",   canPreview: false, color: "#f7df1e" },
  javascript: { label: "JavaScript", ext: "js",   canPreview: false, color: "#f7df1e" },
  ts:         { label: "TypeScript", ext: "ts",   canPreview: false, color: "#3178c6" },
  typescript: { label: "TypeScript", ext: "ts",   canPreview: false, color: "#3178c6" },
  tsx:        { label: "TSX",        ext: "tsx",  canPreview: false, color: "#3178c6" },
  jsx:        { label: "JSX",        ext: "jsx",  canPreview: false, color: "#61dafb" },
  json:       { label: "JSON",       ext: "json", canPreview: false, color: "#292929" },
  python:     { label: "Python",     ext: "py",   canPreview: false, color: "#3572a5" },
  py:         { label: "Python",     ext: "py",   canPreview: false, color: "#3572a5" },
  java:       { label: "Java",       ext: "java", canPreview: false, color: "#b07219" },
  sql:        { label: "SQL",        ext: "sql",  canPreview: false, color: "#e38c00" },
  bash:       { label: "Shell",      ext: "sh",   canPreview: false, color: "#89e051" },
  sh:         { label: "Shell",      ext: "sh",   canPreview: false, color: "#89e051" },
  xml:        { label: "XML",        ext: "xml",  canPreview: false, color: "#f60"    },
  yaml:       { label: "YAML",       ext: "yaml", canPreview: false, color: "#cb171e" },
  yml:        { label: "YAML",       ext: "yaml", canPreview: false, color: "#cb171e" },
  markdown:   { label: "Markdown",   ext: "md",   canPreview: false, color: "#083fa1" },
  md:         { label: "Markdown",   ext: "md",   canPreview: false, color: "#083fa1" },
}

function getLangMeta(lang: string): LangMeta {
  return LANG_META[lang.toLowerCase()] ?? {
    label: lang || "Code",
    ext: "txt",
    canPreview: false,
    color: "#6b7280",
  }
}

// ─── 代码文件卡片（内联展示） ─────────────────────────────────────────────────

interface CodeFileCardProps {
  lang: string
  code: string
  /** 流式生成中：显示生成动画，点击后弹窗内实时追加内容 */
  streaming?: boolean
}

function CodeFileCard({ lang, code, streaming = false }: CodeFileCardProps) {
  const [open, setOpen] = useState(false)
  const meta = getLangMeta(lang)
  const lineCount = code.split("\n").length
  const fileName = `code.${meta.ext}`

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        className="group flex w-full max-w-xs items-center gap-3 rounded-xl border border-border/60 bg-muted/40 px-4 py-3 text-left transition-colors hover:border-border hover:bg-muted/70 active:bg-muted"
      >
        <div
          className="flex size-9 shrink-0 items-center justify-center rounded-lg"
          style={{ backgroundColor: meta.color + "18", border: `1px solid ${meta.color}30` }}
        >
          <FileCodeIcon className="size-4" style={{ color: meta.color }} />
        </div>
        <div className="flex min-w-0 flex-1 flex-col gap-0.5">
          <span className="truncate text-sm font-medium text-foreground">{fileName}</span>
          <span className="flex items-center gap-1.5 text-xs text-muted-foreground">
            {streaming ? (
              <>
                <span className="inline-flex gap-0.5">
                  <span className="size-1 animate-bounce rounded-full bg-muted-foreground/50 [animation-delay:0ms]" />
                  <span className="size-1 animate-bounce rounded-full bg-muted-foreground/50 [animation-delay:150ms]" />
                  <span className="size-1 animate-bounce rounded-full bg-muted-foreground/50 [animation-delay:300ms]" />
                </span>
                生成中
              </>
            ) : (
              <>{meta.label} · {lineCount} 行</>
            )}
          </span>
        </div>
        <MaximizeIcon className="size-3.5 shrink-0 text-muted-foreground/50 transition-colors group-hover:text-muted-foreground" />
      </button>

      {open && (
        <CodeViewerModal
          onClose={() => setOpen(false)}
          lang={lang}
          code={code}
          fileName={fileName}
          meta={meta}
          streaming={streaming}
        />
      )}
    </>
  )
}

// ─── 代码查看弹窗（自定义 Portal，不依赖 Dialog 组件） ────────────────────────

interface CodeViewerModalProps {
  onClose: () => void
  lang: string
  code: string
  fileName: string
  meta: LangMeta
  streaming?: boolean
}

function CodeViewerModal({ onClose, lang: _lang, code, fileName, meta, streaming = false }: CodeViewerModalProps) {
  const [copied, setCopied] = useState(false)
  const [maximized, setMaximized] = useState(false)
  const [activeTab, setActiveTab] = useState<"preview" | "source">("preview")

  // ESC 关闭
  useEffect(() => {
    const handler = (e: KeyboardEvent) => { if (e.key === "Escape") onClose() }
    document.addEventListener("keydown", handler)
    return () => document.removeEventListener("keydown", handler)
  }, [onClose])

  // 打开时锁定 body 滚动
  useEffect(() => {
    document.body.style.overflow = "hidden"
    return () => { document.body.style.overflow = "" }
  }, [])

  const handleCopy = useCallback(async () => {
    try {
      await navigator.clipboard.writeText(code)
      setCopied(true)
      setTimeout(() => setCopied(false), 2000)
    } catch { /* ignore */ }
  }, [code])

  const modal = (
    // 遮罩层
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 backdrop-blur-sm"
      onClick={(e) => { if (e.target === e.currentTarget) onClose() }}
    >
      {/* 弹窗容器：完全自定义，无第三方 overflow 干扰 */}
      <div
        className={cn(
          "flex flex-col overflow-hidden rounded-xl bg-popover shadow-2xl ring-1 ring-border/60 transition-all duration-150",
          maximized
            ? "fixed inset-2"
            : "h-[85vh] w-[96vw] max-w-7xl"
        )}
      >
        {/* ── 标题栏 ── */}
        <div className="flex h-12 shrink-0 items-center justify-between border-b border-border/60 bg-background/80 px-4">
          {/* 左：文件信息 */}
          <div className="flex items-center gap-2.5">
            <div
              className="flex size-6 shrink-0 items-center justify-center rounded"
              style={{ backgroundColor: meta.color + "18", border: `1px solid ${meta.color}30` }}
            >
              <FileIcon className="size-3.5" style={{ color: meta.color }} />
            </div>
            <span className="text-sm font-medium text-foreground">{fileName}</span>
            <span className="rounded border border-border/50 bg-muted/60 px-1.5 py-0.5 text-xs text-muted-foreground">
              {meta.label}
            </span>
            {streaming && (
              <span className="flex items-center gap-1 text-xs text-muted-foreground">
                <span className="inline-flex gap-0.5">
                  <span className="size-1 animate-bounce rounded-full bg-muted-foreground/60 [animation-delay:0ms]" />
                  <span className="size-1 animate-bounce rounded-full bg-muted-foreground/60 [animation-delay:150ms]" />
                  <span className="size-1 animate-bounce rounded-full bg-muted-foreground/60 [animation-delay:300ms]" />
                </span>
                生成中…
              </span>
            )}
          </div>

          {/* 右：Tab 切换（仅 HTML）+ 操作按钮 */}
          <div className="flex items-center gap-1">
            {meta.canPreview && (
              <div className="mr-2 flex items-center rounded-lg border border-border/50 bg-muted/40 p-0.5">
                <button
                  type="button"
                  onClick={() => !streaming && setActiveTab("preview")}
                  disabled={streaming}
                  className={cn(
                    "flex items-center gap-1.5 rounded-md px-3 py-1 text-xs transition-colors",
                    activeTab === "preview" && !streaming
                      ? "bg-background text-foreground shadow-sm"
                      : streaming
                        ? "cursor-not-allowed text-muted-foreground/40"
                        : "text-muted-foreground hover:text-foreground"
                  )}
                >
                  <EyeIcon className="size-3" />预览
                </button>
                <button
                  type="button"
                  onClick={() => setActiveTab("source")}
                  className={cn(
                    "flex items-center gap-1.5 rounded-md px-3 py-1 text-xs transition-colors",
                    activeTab === "source"
                      ? "bg-background text-foreground shadow-sm"
                      : "text-muted-foreground hover:text-foreground"
                  )}
                >
                  <CodeIcon className="size-3" />源码
                </button>
              </div>
            )}

            <Button
              variant="ghost"
              size="sm"
              onClick={handleCopy}
              className="h-7 gap-1.5 px-2.5 text-xs text-muted-foreground hover:text-foreground"
            >
              {copied
                ? <><CheckIcon className="size-3.5 text-emerald-500" />已复制</>
                : <><CopyIcon className="size-3.5" />复制</>
              }
            </Button>

            <Button
              variant="ghost"
              size="icon"
              onClick={() => setMaximized((v) => !v)}
              className="size-7 text-muted-foreground hover:text-foreground"
              title={maximized ? "还原" : "最大化"}
            >
              {maximized
                ? <Minimize2Icon className="size-3.5" />
                : <Maximize2Icon className="size-3.5" />
              }
            </Button>

            <Button
              variant="ghost"
              size="icon"
              onClick={onClose}
              className="size-7 text-muted-foreground hover:text-foreground"
            >
              <XIcon className="size-3.5" />
            </Button>
          </div>
        </div>

        {/* ── 内容区：flex-1 撑满剩余高度，overflow-hidden 锁死，只有内层滚动 ── */}
        <div className="flex min-h-0 flex-1 overflow-hidden">
          {meta.canPreview && !streaming ? (
            activeTab === "preview" ? (
              <iframe
                srcDoc={code}
                sandbox="allow-scripts allow-same-origin"
                className="h-full w-full border-0"
                title="HTML 预览"
              />
            ) : (
              <SourceView code={code} streaming={streaming} />
            )
          ) : (
            <SourceView code={code} streaming={streaming} />
          )}
        </div>
      </div>
    </div>
  )

  return createPortal(modal, document.body)
}

// ─── 源码视图（带行号，自身负责滚动） ────────────────────────────────────────

function SourceView({ code, streaming = false }: { code: string; streaming?: boolean }) {
  const lines = code.split("\n")

  return (
    <div className="flex w-full overflow-auto bg-[#1e1e2e]">
      {/* 行号列：sticky 左侧 */}
      <div className="sticky left-0 z-10 select-none shrink-0 border-r border-white/8 bg-[#1e1e2e] px-3 py-4 text-right font-mono text-xs leading-5 text-white/25">
        {lines.map((_, i) => (
          <div key={i}>{i + 1}</div>
        ))}
      </div>
      {/* 代码列 */}
      <pre className="flex-1 px-4 py-4 font-mono text-xs leading-5 text-[#cdd6f4] whitespace-pre">
        <code>{code}</code>
        {streaming && (
          <span className="ml-0.5 inline-block h-3.5 w-0.5 animate-pulse rounded-full bg-[#cdd6f4]/70 align-middle" />
        )}
      </pre>
    </div>
  )
}

// ─── 解析 Markdown 代码块 ─────────────────────────────────────────────────────

export interface TextSegment { type: "text"; content: string }
export interface CodeSegment  { type: "code"; lang: string; code: string }
export type ContentSegment = TextSegment | CodeSegment

export function parseCodeBlocks(text: string): ContentSegment[] {
  const segments: ContentSegment[] = []
  const regex = /```(\w*)\n([\s\S]*?)```/g
  let lastIndex = 0
  let match: RegExpExecArray | null

  while ((match = regex.exec(text)) !== null) {
    if (match.index > lastIndex) {
      segments.push({ type: "text", content: text.slice(lastIndex, match.index) })
    }
    segments.push({ type: "code", lang: match[1] || "text", code: match[2] })
    lastIndex = match.index + match[0].length
  }

  if (lastIndex < text.length) {
    segments.push({ type: "text", content: text.slice(lastIndex) })
  }

  return segments.length > 0 ? segments : [{ type: "text", content: text }]
}

export { CodeFileCard }

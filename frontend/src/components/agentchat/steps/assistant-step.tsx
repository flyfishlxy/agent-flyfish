import { AlertCircleIcon } from "lucide-react"
import ReactMarkdown from "react-markdown"
import remarkGfm from "remark-gfm"
import { cn } from "@/lib/utils"
import type { AssistantStep } from "@/lib/agui/types"
import { CodeFileCard, parseCodeBlocks } from "./code-block"
import type { ContentSegment } from "./code-block"

interface AssistantStepProps {
  step: AssistantStep
}

/** 检测内容是否为裸 HTML 文档（无 ``` 包裹），整段内容以 HTML 开头 */
function isBareHtmlDocument(text: string): boolean {
  const trimmed = text.trimStart()
  return (
    trimmed.startsWith("<!DOCTYPE") ||
    trimmed.startsWith("<!doctype") ||
    trimmed.startsWith("<html") ||
    trimmed.startsWith("<HTML") ||
    trimmed.startsWith("<?xml") ||
    trimmed.startsWith("<head") ||
    trimmed.startsWith("<HEAD")
  )
}

/**
 * 检测内容中是否包含内嵌的 HTML 文档（前面有文字说明，后面跟着 HTML）。
 * 返回 { before, html } 或 null。
 */
function splitEmbeddedHtml(text: string): { before: string; html: string } | null {
  // 按优先级依次匹配各种 HTML 文档起始标记
  const patterns = [
    /^([\s\S]+?)(<!DOCTYPE[\s\S]+)$/i,
    /^([\s\S]+?)(<html[\s>][\s\S]+)$/i,
    /^([\s\S]+?)(<head[\s>][\s\S]*<\/head>[\s\S]*)$/i,
    /^([\s\S]+?)(<\?xml[\s\S]+)$/i,
  ]

  for (const pattern of patterns) {
    const match = text.match(pattern)
    if (match) {
      return { before: match[1], html: match[2] }
    }
  }
  return null
}

/**
 * 正文步骤：Markdown 渲染 + 流式光标。
 *
 * 特殊处理：
 *  1. 内容本身就是裸 HTML 文档（以 <!DOCTYPE 或 <html 开头）→ 直接渲染 CodeFileCard
 *  2. 内容包含 ```lang 代码块 → 分段渲染，代码块变 CodeFileCard
 *  3. 流式时检测到未闭合代码块 → 立即渲染占位卡片，代码内容隐藏
 */
function AssistantStepView({ step }: AssistantStepProps) {
  const isStreaming = step.status === "streaming"
  const isError = step.status === "error"

  if (isError) {
    return (
      <div className="flex items-center gap-2 rounded-2xl rounded-tl-sm bg-destructive/8 px-4 py-3 text-sm text-destructive ring-1 ring-destructive/20">
        <AlertCircleIcon className="size-3.5 shrink-0" />
        {step.content || "请求出错，请重试"}
      </div>
    )
  }

  if (!step.content && isStreaming) {
    return (
      <div className="rounded-2xl rounded-tl-sm bg-muted/60 px-4 py-3 ring-1 ring-border/40">
        <span className="inline-block h-3.5 w-0.5 animate-pulse rounded-full bg-foreground/40" />
      </div>
    )
  }

  // 裸 HTML 文档：流式时显示生成中卡片，完成后显示正常卡片
  if (isBareHtmlDocument(step.content)) {
    return <CodeFileCard lang="html" code={step.content} streaming={isStreaming} />
  }

  // 内嵌 HTML 文档：前面有文字说明 + 后面跟着完整 HTML
  const embeddedHtml = splitEmbeddedHtml(step.content)
  if (embeddedHtml) {
    const beforeTrimmed = embeddedHtml.before.trim()
    return (
      <div className="flex flex-col gap-2">
        {beforeTrimmed && (
          <div className="rounded-2xl rounded-tl-sm bg-muted/60 px-4 py-3 text-sm leading-relaxed text-foreground ring-1 ring-border/40">
            <MarkdownContent content={beforeTrimmed} />
          </div>
        )}
        <CodeFileCard lang="html" code={embeddedHtml.html} streaming={isStreaming} />
      </div>
    )
  }

  // 流式和完成都走统一的分段渲染路径
  const segments = parseStreamingSegments(step.content, isStreaming)
  const hasCodeBlock = segments.some((s) => s.type === "code" || s.type === "code-streaming")

  if (!hasCodeBlock) {
    return (
      <div className="rounded-2xl rounded-tl-sm bg-muted/60 px-4 py-3 text-sm leading-relaxed text-foreground ring-1 ring-border/40">
        <MarkdownContent content={step.content} />
        {isStreaming && (
          <span className="ml-0.5 inline-block h-3.5 w-0.5 animate-pulse rounded-full bg-current opacity-70 align-middle" />
        )}
      </div>
    )
  }

  return (
    <div className="flex flex-col gap-2">
      {segments.map((seg, i) => {
        if (seg.type === "code") {
          return <CodeFileCard key={i} lang={seg.lang} code={seg.code} streaming={false} />
        }

        if (seg.type === "code-streaming") {
          return <CodeFileCard key={i} lang={seg.lang} code={seg.code} streaming={true} />
        }

        const trimmed = seg.content.trim()
        if (!trimmed) return null
        return (
          <div
            key={i}
            className="rounded-2xl rounded-tl-sm bg-muted/60 px-4 py-3 text-sm leading-relaxed text-foreground ring-1 ring-border/40"
          >
            <MarkdownContent content={trimmed} />
            {isStreaming && i === segments.length - 1 && (
              <span className="ml-0.5 inline-block h-3.5 w-0.5 animate-pulse rounded-full bg-current opacity-70 align-middle" />
            )}
          </div>
        )
      })}
    </div>
  )
}

// ─── 流式感知的分段解析 ───────────────────────────────────────────────────────

type StreamingSegment =
  | ContentSegment
  | { type: "code-streaming"; lang: string; code: string }

/**
 * 解析内容，流式时额外处理"未闭合的代码块"：
 * 检测到 ```lang\n 但还没有结束的 ``` → type: "code-streaming"
 */
function parseStreamingSegments(text: string, isStreaming: boolean): StreamingSegment[] {
  if (!isStreaming) {
    return parseCodeBlocks(text)
  }

  // 检查是否有未闭合的代码块
  const openMatch = text.match(/^([\s\S]*?)```(\w*)\n([\s\S]*)$/s)
  if (!openMatch) {
    // 没有代码块开始标记，纯文本
    return [{ type: "text", content: text }]
  }

  const [, beforeText, lang, partialCode] = openMatch

  // 检查这个代码块是否已经闭合
  const closeIdx = partialCode.indexOf("\n```")
  if (closeIdx !== -1) {
    // 已闭合，走完整解析
    return parseCodeBlocks(text)
  }

  // 未闭合：beforeText 是代码块前的文本，partialCode 是正在生成的代码
  const segments: StreamingSegment[] = []
  if (beforeText.trim()) {
    segments.push({ type: "text", content: beforeText })
  }
  segments.push({ type: "code-streaming", lang: lang || "text", code: partialCode })
  return segments
}

// ─── Markdown 渲染 ────────────────────────────────────────────────────────────

function MarkdownContent({ content }: { content: string }) {
  return (
    <div
      className={cn(
        "prose prose-sm dark:prose-invert max-w-none break-words",
        "[&>*:first-child]:mt-0 [&>*:last-child]:mb-0",
        "[&_code]:rounded [&_code]:bg-muted [&_code]:px-1 [&_code]:py-0.5 [&_code]:text-xs [&_code]:font-mono",
        "[&_pre]:rounded-lg [&_pre]:bg-[#1e1e2e] [&_pre]:p-3 [&_pre]:text-xs [&_pre_code]:bg-transparent [&_pre_code]:p-0 [&_pre_code]:text-[#cdd6f4]",
      )}
    >
      <ReactMarkdown
        remarkPlugins={[remarkGfm]}
        components={{
          a: ({ node: _node, ...props }) => (
            <a
              {...props}
              className="font-medium text-primary underline decoration-primary/40 underline-offset-4 transition-colors hover:text-primary/80 hover:decoration-primary focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
              target="_blank"
              rel="noopener noreferrer"
            />
          ),
        }}
      >
        {content}
      </ReactMarkdown>
    </div>
  )
}

export { AssistantStepView }

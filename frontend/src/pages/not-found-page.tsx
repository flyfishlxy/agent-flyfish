import { Link } from "react-router"
import { ArrowRightIcon, CircleAlertIcon } from "lucide-react"

import { Button } from "@/components/ui/button"

function NotFoundPage() {
  return (
    <section className="flex min-h-[50vh] flex-col items-center justify-center gap-4 rounded border border-[#d5dae7] bg-card p-8 text-center shadow-[0_2px_8px_rgba(35,40,51,0.08)]">
      <div className="flex size-[72px] items-center justify-center rounded-full bg-[#fceaeb] text-[#e54850]">
        <CircleAlertIcon className="size-8" />
      </div>
      <div className="flex max-w-md flex-col gap-2">
        <h1 className="text-base leading-6 font-normal text-muted-foreground">
          404
        </h1>
        <p className="text-sm leading-5 text-[#98a6bc]">
          抱歉，当前路由没有对应的组件展示页
        </p>
      </div>
      <Button asChild>
        <Link to="/">
          返回总览
          <ArrowRightIcon data-icon="inline-end" />
        </Link>
      </Button>
    </section>
  )
}

export { NotFoundPage }

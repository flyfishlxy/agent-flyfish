import { SparklesIcon } from "lucide-react"

type PageHeadingProps = {
  title: string
  description: string
}

function PageHeading({ title, description }: PageHeadingProps) {
  return (
    <section className="flex flex-col gap-3 border-l-4 border-primary bg-card px-5 py-4 shadow-[0_2px_8px_rgba(35,40,51,0.08)]">
      <div className="flex w-fit items-center gap-2 rounded-full bg-[#eef4ff] px-3 py-1 text-sm leading-5 text-primary">
        <SparklesIcon className="size-4" />
        <span>UI 组件规范</span>
      </div>
      <div className="flex max-w-3xl flex-col gap-2">
        <h1 className="font-heading text-xl leading-7 font-medium tracking-normal text-foreground">
          {title}
        </h1>
        <p className="text-sm leading-5 text-muted-foreground">{description}</p>
      </div>
    </section>
  )
}

export { PageHeading }

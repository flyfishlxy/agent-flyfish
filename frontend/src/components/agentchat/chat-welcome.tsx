function ChatWelcome() {
  return (
    <div className="flex flex-1 flex-col items-center justify-center gap-10 px-6 py-12">
      <div className="flex flex-col items-center gap-3 text-center">
        <div className="flex size-14 items-center justify-center rounded-2xl bg-primary/6 ring-1 ring-primary/12">
          <span className="text-2xl">🌐</span>
        </div>
        <div className="flex flex-col gap-1.5">
          <h2 className="text-xl font-semibold tracking-tight text-foreground">
            您好，我是 Flyfish 智能体
          </h2>
          <p className="max-w-sm text-sm leading-relaxed text-muted-foreground">
            专业的智能助手，理解需求并协调多智能体协作完成任务
          </p>
        </div>
      </div>
    </div>
  )
}

export { ChatWelcome }

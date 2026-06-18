import { ssePostJson } from "@/api"
import { beforeEach, describe, expect, it, vi } from "vitest"

import { runAgent } from "./agui-client"
import type { RunAgentInput } from "./types"

vi.mock("@/api", () => ({
  ssePostJson: vi.fn(async () => undefined),
}))

const input: RunAgentInput = {
  threadId: "thread-1",
  runId: "run-1",
  messages: [],
}

describe("runAgent", () => {
  beforeEach(() => {
    vi.stubEnv("VITE_API_BASE_URL", "http://127.0.0.1:9977/agent-flyfish")
    vi.mocked(ssePostJson).mockClear()
  })

  it("posts to backend agui url from env", async () => {
    await runAgent("mainAgent", input, {})

    expect(ssePostJson).toHaveBeenCalledWith(
      "http://127.0.0.1:9977/agent-flyfish/api/ai/agui/run/session/mainAgent",
      expect.objectContaining({ data: input })
    )
  })
})

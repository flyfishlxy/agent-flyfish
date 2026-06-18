package com.flyfish.agent.agent.common.progress;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

/**
 * 子 Agent 向主 Agent 上报当前执行进度。
 *
 * <p>子智能体在执行长流程任务时，通过调用本工具在各阶段节点上报进度文案。
 * 上报内容通过日志输出，后续可扩展为写入共享存储供前端轮询。
 *
 * 
 * @since 2026-05-20
 */
@Slf4j
public class SubAgentProgressTool {

    private final String subAgentName;

    public SubAgentProgressTool(String subAgentName) {
        this.subAgentName = subAgentName;
    }

    @Tool(
            name = "report_subagent_progress",
            description = """
                    向用户界面上报当前执行阶段的一句话进度（中文）。
                    每进入一个新阶段必须先调用本工具，再执行查询、分析或输出终态等操作。
                    参数 stage 为面向用户的短句，建议以「正在」开头，不超过 24 字。""")
    public Mono<String> reportSubAgentProgress(
            @ToolParam(name = "stage", description = "阶段说明，例如：正在查询月度结余数据", required = true)
            String stage) {
        return Mono.deferContextual(ctx -> {
            String threadId = ctx.getOrDefault("agent.threadId", "");

            String normalized = stage == null ? "" : stage.trim();
            if (normalized.isEmpty()) {
                return Mono.just("skipped: empty stage");
            }
            if (normalized.length() > 80) {
                normalized = normalized.substring(0, 80);
            }

            log.info("子智能体进度上报 [{}] thread={}: {}", subAgentName, threadId, normalized);
            return Mono.just("ok");
        });
    }
}

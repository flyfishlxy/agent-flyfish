package com.flyfish.agent.agent.common.config;

import com.flyfish.agent.tool.hitl.HitlTool;
import com.flyfish.agent.tool.tools.CurrentTimeTool;
import io.agentscope.core.tool.Toolkit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 共享 Toolkit 配置，独立于 MainAgentConfig 以避免循环依赖。
 * <p>
 * Toolkit 供主 Agent 使用；子智能体已改用 HarnessAgent 的 subagentFactory 注册，不再挂载到本 Toolkit。
 * <p>
 * MCP 能力已下沉到子智能体（如健管智能体），主智能体不再注册 MCP。
 *
 * @since 2026-06-10
 */
@Slf4j
@Configuration
public class ToolkitConfig {

    /**
     * 共享 Toolkit Bean：本地工具 + HITL。
     * mainAgent() 每次调用 copy() 产生线程独立副本。
     */
    @Bean
    public Toolkit sharedToolkit() {
        Toolkit toolkit = new Toolkit();

        toolkit.registerTool(new CurrentTimeTool());
        toolkit.registerSchema(HitlTool.ASK_USER);
        toolkit.registerSchema(HitlTool.APPROVE_ACTION);
        toolkit.registerSchema(HitlTool.CLARIFY_REQUIREMENT);

        log.info("Shared Toolkit built with local tools");
        return toolkit;
    }
}

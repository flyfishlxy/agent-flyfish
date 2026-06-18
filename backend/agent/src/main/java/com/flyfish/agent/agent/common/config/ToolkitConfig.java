package com.flyfish.agent.agent.common.config;

import com.flyfish.agent.agent.SubAgentToMainAgentToolkitRegistrar;
import com.flyfish.agent.agent.mcp.McpToolkitFactory;
import com.flyfish.agent.tool.hitl.HitlTool;
import com.flyfish.agent.tool.tools.CurrentTimeTool;
import io.agentscope.core.tool.Toolkit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Optional;

/**
 * 共享 Toolkit 配置，独立于 MainAgentConfig 以避免循环依赖。
 * <p>
 * Toolkit 供 SkillBox 和 MainAgent 共同使用。
 *
 * 
 * @since 2026-06-10
 */
@Slf4j
@Configuration
public class ToolkitConfig {

    private final McpToolkitFactory mcpToolkitFactory;
    private final List<SubAgentToMainAgentToolkitRegistrar> subAgentRegistrars;

    public ToolkitConfig(McpToolkitFactory mcpToolkitFactory,
                         Optional<List<SubAgentToMainAgentToolkitRegistrar>> subAgentRegistrars) {
        this.mcpToolkitFactory = mcpToolkitFactory;
        this.subAgentRegistrars = subAgentRegistrars.orElse(List.of());
    }

    /**
     * 共享 Toolkit Bean：本地工具 + HITL + MCP + 子智能体。
     * SkillBox 会在此基础上注册 load_skill_through_path 工具。
     * createMainAgent() 每次调用 copy() 产生线程独立副本。
     */
    @Bean
    public Toolkit sharedToolkit() {
        Toolkit toolkit = new Toolkit();

        toolkit.registerTool(new CurrentTimeTool());
        toolkit.registerSchema(HitlTool.ASK_USER);
        toolkit.registerSchema(HitlTool.APPROVE_ACTION);
        toolkit.registerSchema(HitlTool.CLARIFY_REQUIREMENT);
        mcpToolkitFactory.registerTo(toolkit, "mainAgent");
        for (SubAgentToMainAgentToolkitRegistrar registrar : subAgentRegistrars) {
            registrar.registerTo(toolkit);
        }

        log.info("Shared Toolkit built with local tools + MCP + sub-agents");
        return toolkit;
    }
}

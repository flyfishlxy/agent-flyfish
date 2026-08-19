package com.flyfish.agent.agent.healthagent;

import com.flyfish.agent.agent.SubAgentRegistry;
import com.flyfish.agent.agent.common.config.SkillRepositoryConfig;
import com.flyfish.agent.agent.common.progress.SubAgentProgressTool;
import com.flyfish.agent.agent.common.stats.SkillStatisticsMiddleware;
import com.flyfish.agent.agent.mcp.McpToolkitFactory;
import com.flyfish.agent.biz.dal.common.mapper.SkillCallStatsMapper;
import com.flyfish.agent.infrastructure.util.PromptReader;
import io.agentscope.core.agent.Agent;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.dashscope.DashScopeChatModel;
import io.agentscope.extensions.model.dashscope.EndpointType;
import io.agentscope.extensions.model.dashscope.formatter.DashScopeChatFormatter;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.memory.compaction.CompactionConfig;
import io.agentscope.spring.boot.agui.common.AguiAgentRegistryCustomizer;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * 健管智能体配置。
 * <p>
 * 管理用户健康，查询疾病档案、健康指标、检查检验、用药记录等信息，
 * 并基于查询结果制定饮食、运动等健康管理方案。
 * <p>
 * 通过 {@link HarnessAgent.Builder#subagentFactory} 暴露，由主 Agent 通过 agent_spawn 工具动态创建。
 *
 * @since 2026-06-22
 */
@Slf4j
@Configuration
public class HealthAgentConfig {

    public static final String SUB_AGENT_NAME = "健康管理师";

    /**
     * 统一英文 code，subagentFactory 注册 key、AG-UI 独立入口 agentId、前端 skill.id 三处共用。
     * 主 Agent 通过 agent_spawn 协调时，框架会自动生成工具名 agent_health-manager。
     */
    public static final String AGENT_CODE = "health-manager";

    /** MCP 授权标识：对应配置 agentflyfish.mcp.agent-servers.<code> 的 key */
    public static final String MCP_AGENT_CODE = "healthagent";

    private final SkillCallStatsMapper skillCallStatsMapper;
    private final SubAgentRegistry subAgentRegistry;
    private final SkillRepositoryConfig skillRepositoryConfig;
    private final McpToolkitFactory mcpToolkitFactory;

    private volatile Toolkit sharedToolkit;

    @Value("${spring.ai.dashscope.api-key}")
    private String dashScopeApiKey;

    /** 本智能体独立的 Model 实例，延迟构建并复用 */
    private volatile Model textModel;

    public HealthAgentConfig(SkillCallStatsMapper skillCallStatsMapper,
                             SubAgentRegistry subAgentRegistry,
                             SkillRepositoryConfig skillRepositoryConfig,
                             McpToolkitFactory mcpToolkitFactory) {
        this.skillCallStatsMapper = skillCallStatsMapper;
        this.subAgentRegistry = subAgentRegistry;
        this.skillRepositoryConfig = skillRepositoryConfig;
        this.mcpToolkitFactory = mcpToolkitFactory;
    }

    /**
     * 启动时注册前端展示元数据，保证无需 spawn 也能出现在专家列表。
     */
    @PostConstruct
    public void registerToSubAgentRegistry() {
        subAgentRegistry.register(
                SUB_AGENT_NAME,
                "健康指标与用药记录管理、疾病档案查询、四类疾病风险评估、健康管理方案制定与效果评价",
                AGENT_CODE,
                "HeartPulse", "在线 · 专注健康管理",
                List.of("疾病档案查询", "健康指标管理", "用药记录管理", "疾病风险评估", "管理方案制定", "管理效果评价"),
                List.of("健康档案", "风险评估", "方案制定", "效果评价"),
                "帮我评估一下这位患者的高血压风险，并制定饮食运动管理方案。");
    }

    /**
     * 构建健管智能体独立的 Model 实例（线程安全懒加载，复用同一实例）。
     * 不暴露为 Spring Bean，避免与 MainAgentConfig.textModel 同名冲突。
     */
    private Model getTextModel() {
        if (textModel == null) {
            synchronized (this) {
                if (textModel == null) {
                    textModel = DashScopeChatModel.builder()
                            .apiKey(dashScopeApiKey)
                            .modelName("qwen3.6-flash")
                            .endpointType(EndpointType.MULTIMODAL)
                            .stream(true)
                            .formatter(new DashScopeChatFormatter())
                            .build();
                }
            }
        }
        return textModel;
    }

    /**
     * 公开方法：创建健管 Agent 实例（供主 Agent 的 subagentFactory 调用）。
     * 每次调用返回全新实例，避免状态泄漏。
     */
    public Agent createAgent() {
        ensureToolkit();

        String systemPrompt = PromptReader.readPrompt("healthagent/system.md");

        CompactionConfig compactionConfig = CompactionConfig.builder()
                .triggerMessages(30)
                .keepMessages(10)
                .build();

        return HarnessAgent.builder()
                .name(SUB_AGENT_NAME)
                .sysPrompt(systemPrompt)
                .model(getTextModel())
                .toolkit(sharedToolkit.copy())
                .compaction(compactionConfig)
                .middleware(new SkillStatisticsMiddleware(skillCallStatsMapper, SUB_AGENT_NAME, false))
                .skillRepository(skillRepositoryConfig.createForAgent("healthagent"))
                .maxIters(15)
                .disableFilesystemTools()
                .disableShellTool()
                .disableMemoryTools()
                .disableWorkspaceContext()
                .build();
    }

    private void ensureToolkit() {
        if (sharedToolkit == null) {
            synchronized (this) {
                if (sharedToolkit == null) {
                    sharedToolkit = buildSharedToolkit();
                }
            }
        }
    }

    private Toolkit buildSharedToolkit() {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(new SubAgentProgressTool(SUB_AGENT_NAME));
        toolkit.registerTool(new HealthAgentTools());
        mcpToolkitFactory.registerTo(toolkit, MCP_AGENT_CODE);
        return toolkit;
    }

    /**
     * 顶层 Agent Bean（单例），供 AG-UI HTTP 入口直接调用。
     * 前端选中专家后直接用 {@link #AGENT_CODE} 作为 agentId 路由到本智能体，无需经主 Agent 调度。
     */
    @Bean
    public Agent healthAgent() {
        return createAgent();
    }

    /**
     * 注册到 AG-UI Registry，使前端可通过 agentId={@link #AGENT_CODE} 直接调用。
     */
    @Bean
    public AguiAgentRegistryCustomizer healthAgentRegistryCustomizer(Agent healthAgent) {
        return registry -> registry.registerFactory(AGENT_CODE, () -> healthAgent);
    }
}

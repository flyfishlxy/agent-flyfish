package com.flyfish.agent.agent.healthagent;

import com.flyfish.agent.agent.SubAgentRegistry;
import com.flyfish.agent.agent.SubAgentToMainAgentToolkitRegistrar;
import com.flyfish.agent.agent.common.progress.SubAgentProgressTool;
import com.flyfish.agent.agent.common.stats.SkillStatisticsHook;
import com.flyfish.agent.biz.dal.common.mapper.SkillCallStatsMapper;
import com.flyfish.agent.infrastructure.util.PromptReader;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.formatter.dashscope.DashScopeChatFormatter;
import io.agentscope.core.memory.autocontext.AutoContextConfig;
import io.agentscope.core.memory.autocontext.AutoContextHook;
import io.agentscope.core.memory.autocontext.AutoContextMemory;
import io.agentscope.core.model.DashScopeChatModel;
import io.agentscope.core.model.EndpointType;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.subagent.SubAgentConfig;
import io.agentscope.core.tool.subagent.SubAgentProvider;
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
 * 通过 {@link SubAgentProvider} 暴露，由主 Agent 的 Toolkit 以 SubAgentTool 形式挂载。
 * <p>
 * Model 实例由本配置独立构建，不依赖 MainAgentConfig 的 Bean，避免跨智能体耦合。
 *
 * @since 2026-06-22
 */
@Slf4j
@Configuration
public class HealthAgentConfig {

    public static final String SUB_AGENT_NAME = "健康管理师";
    public static final String MAIN_AGENT_SUB_AGENT_TOOL_NAME = "agent_health_manager";

    private final SkillCallStatsMapper skillCallStatsMapper;
    private final SubAgentRegistry subAgentRegistry;

    private volatile Toolkit sharedToolkit;

    @Value("${spring.ai.dashscope.api-key}")
    private String dashScopeApiKey;

    /** 本智能体独立的 Model 实例，延迟构建并复用 */
    private volatile Model textModel;

    public HealthAgentConfig(SkillCallStatsMapper skillCallStatsMapper,
                             SubAgentRegistry subAgentRegistry) {
        this.skillCallStatsMapper = skillCallStatsMapper;
        this.subAgentRegistry = subAgentRegistry;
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
     * 向主 Agent 提供：以 SubAgentTool 形式将 healthAgent 挂到其 Toolkit 上。
     */
    @Bean
    public SubAgentToMainAgentToolkitRegistrar healthSubAgentToMainAgentRegistration() {
        sharedToolkit = buildSharedToolkit();
        SubAgentProvider<ReActAgent> provider = this::createHealthAgent;

        subAgentRegistry.register(
                SUB_AGENT_NAME,
                "查询疾病档案、健康指标、检查检验、用药记录，制定个性化饮食运动健康管理方案",
                MAIN_AGENT_SUB_AGENT_TOOL_NAME,
                "HeartPulse", "在线 · 专注健康管理",
                List.of("疾病档案查询", "健康指标分析", "检查检验解读", "用药管理", "饮食方案", "运动处方"),
                List.of("健康档案", "指标分析", "方案制定", "用药指导"),
                "帮我查一下最近的健康指标，制定一个饮食运动方案。");

        return toolkit -> {
            String description = "健管智能体，查询用户的疾病档案、健康指标、检查检验报告、用药记录，"
                    + "并基于数据制定个性化的饮食控制、运动管理、用药提醒等健康管理方案。";
            toolkit.registration()
                    .subAgent(provider,
                            SubAgentConfig.builder()
                                    .toolName(MAIN_AGENT_SUB_AGENT_TOOL_NAME)
                                    .description(description)
                                    .forwardEvents(true)
                                    .build())
                    .apply();
            log.info("mainAgent 子智能体注册完成, toolName={}", MAIN_AGENT_SUB_AGENT_TOOL_NAME);
        };
    }

    /**
     * 公开方法：创建健管 Agent 实例（供外部调用）。
     * 每次调用返回全新实例，避免状态泄漏。
     */
    public ReActAgent createAgent() {
        return createHealthAgent();
    }

    private ReActAgent createHealthAgent() {
        String systemPrompt = PromptReader.readPrompt("healthagent/system.md");

        AutoContextConfig autoContextConfig = AutoContextConfig.builder()
                .msgThreshold(30)
                .lastKeep(10)
                .tokenRatio(0.3)
                .build();
        Model model = getTextModel();
        AutoContextMemory memory = new AutoContextMemory(autoContextConfig, model);

        return ReActAgent.builder()
                .name(SUB_AGENT_NAME)
                .sysPrompt(systemPrompt)
                .model(model)
                .memory(memory)
                .toolkit(sharedToolkit.copy())
                .hook(new AutoContextHook())
                .hook(new SkillStatisticsHook(skillCallStatsMapper, null, SUB_AGENT_NAME, false))
                .maxIters(15)
                .build();
    }

    private Toolkit buildSharedToolkit() {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(new SubAgentProgressTool(MAIN_AGENT_SUB_AGENT_TOOL_NAME));
        toolkit.registerTool(new HealthAgentTools());
        return toolkit;
    }
}

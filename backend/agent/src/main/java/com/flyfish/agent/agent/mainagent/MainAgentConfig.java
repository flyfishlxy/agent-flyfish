package com.flyfish.agent.agent.mainagent;

import com.flyfish.agent.agent.common.config.SkillRepositoryConfig;
import com.flyfish.agent.agent.common.stats.SkillStatisticsMiddleware;
import com.flyfish.agent.agent.healthagent.HealthAgentConfig;
import com.flyfish.agent.biz.dal.common.mapper.SkillCallStatsMapper;
import com.flyfish.agent.infrastructure.util.PromptReader;
import io.agentscope.core.agent.Agent;
import io.agentscope.core.model.ExecutionConfig;
import io.agentscope.core.model.Model;
import io.agentscope.core.permission.PermissionContextState;
import io.agentscope.core.permission.PermissionMode;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.dashscope.DashScopeChatModel;
import io.agentscope.extensions.model.dashscope.EndpointType;
import io.agentscope.extensions.model.dashscope.formatter.DashScopeChatFormatter;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.memory.compaction.CompactionConfig;
import io.agentscope.spring.boot.agui.common.AguiAgentRegistryCustomizer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * 主智能体配置，注册 mainAgent 工厂。
 *
 * <p>v2 迁移：ReActAgent → HarnessAgent；AutoContextMemory → CompactionConfig；
 * Hook → Middleware；子智能体通过 {@link HarnessAgent.Builder#subagentFactory} 注册。
 *
 * @since 2026-05-20
 */
@Slf4j
@Configuration
public class MainAgentConfig {

    @Value("${spring.ai.dashscope.api-key}")
    private String dashScopeApiKey;

    /** 应用业务上下文描述，用于安全护栏分类提示词 */
    @Value("${agentflyfish.safety.app-context:}")
    private String safetyAppContext;

    /** 安全拒回复文案 */
    @Value("${agentflyfish.safety.refusal-text:}")
    private String safetyRefusalText;

    /** 安全分类模型（独立实例，与主推理上下文隔离） */
    private volatile Model safetyModel;

    private final SkillCallStatsMapper skillCallStatsMapper;
    private final HealthAgentConfig healthAgentConfig;
    private final SkillRepositoryConfig skillRepositoryConfig;
    private final Toolkit sharedToolkit;

    public MainAgentConfig(SkillCallStatsMapper skillCallStatsMapper,
                           HealthAgentConfig healthAgentConfig,
                           SkillRepositoryConfig skillRepositoryConfig,
                           Toolkit sharedToolkit) {
        this.skillCallStatsMapper = skillCallStatsMapper;
        this.healthAgentConfig = healthAgentConfig;
        this.skillRepositoryConfig = skillRepositoryConfig;
        this.sharedToolkit = sharedToolkit;
    }

    @Bean
    public Model textModel() {
        return DashScopeChatModel.builder()
                .apiKey(dashScopeApiKey)
                .modelName("qwen3.6-flash")
                .endpointType(EndpointType.MULTIMODAL)
                .stream(true)
                .formatter(new DashScopeChatFormatter())
                .build();
    }

    @Bean
    public Agent mainAgent(Model textModel) {
        String systemPrompt = PromptReader.readPrompt("mainagent/system.md");

        // HarnessAgent 对话压缩配置（替代 v1 AutoContextMemory）
        CompactionConfig compactionConfig = CompactionConfig.builder()
                .triggerMessages(60)
                .keepMessages(40)
                .triggerTokens(83000)
                .flushBeforeCompact(false)
                .build();

        // BYPASS 模式放行所有工具调用（项目已有 SafetyGuardMiddleware 安全检查 +
        // disableFilesystemTools/disableShellTool 危险工具禁用，权限系统冗余）
        PermissionContextState permCtx = PermissionContextState.builder()
                .mode(PermissionMode.BYPASS)
                .build();

        HarnessAgent agent = HarnessAgent.builder()
                .name("mainAgent")
                .sysPrompt(systemPrompt)
                .model(textModel)
                .toolkit(sharedToolkit.copy())
                .compaction(compactionConfig)
                .middleware(new SafetyGuardMiddleware(getSafetyModel(), safetyAppContext, safetyRefusalText))
                .middleware(new SkillStatisticsMiddleware(skillCallStatsMapper, "mainAgent", true))
                .maxIters(30)
                .permissionContext(permCtx)
                .toolExecutionConfig(ExecutionConfig.builder()
                        .timeout(Duration.ofMinutes(30))
                        .build())
                .skillRepository(skillRepositoryConfig.createForAgent("mainagent"))
                .subagentFactory(HealthAgentConfig.AGENT_CODE, name -> healthAgentConfig.createAgent())
                .disableFilesystemTools()
                .disableShellTool()
                .disableMemoryTools()
                .disableWorkspaceContext()
                .build();

        // 强制移除框架自动注册的 wait_async_results 工具，防止模型走异步模式
        agent.getToolkit().removeTool("wait_async_results");
        return agent;
    }

    @Bean
    public AguiAgentRegistryCustomizer mainAgentRegistryCustomizer(Agent mainAgent) {
        return registry -> registry.registerFactory("mainAgent", () -> mainAgent);
    }

    /**
     * 安全分类模型（延迟初始化，复用同一实例）。
     * 使用与主推理相同的 API Key，独立上下文以防越狱污染。
     */
    private Model getSafetyModel() {
        if (safetyModel == null) {
            synchronized (this) {
                if (safetyModel == null) {
                    safetyModel = DashScopeChatModel.builder()
                            .apiKey(dashScopeApiKey)
                            .modelName("qwen3.6-flash")
                            .endpointType(EndpointType.MULTIMODAL)
                            .stream(false)
                            .formatter(new DashScopeChatFormatter())
                            .build();
                }
            }
        }
        return safetyModel;
    }
}

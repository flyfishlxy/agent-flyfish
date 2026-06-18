package com.flyfish.agent.agent.mainagent;

import com.flyfish.agent.agent.common.longterm.core.MemoryRequestContext;
import com.flyfish.agent.agent.common.longterm.core.MemoryRequestContextHolder;
import com.flyfish.agent.agent.common.longterm.core.MemorySwitchService;
import com.flyfish.agent.agent.common.longterm.core.PersistentLongTermMemory;
import com.flyfish.agent.agent.common.longterm.model.MemoryRecordContext;
import com.flyfish.agent.agent.common.longterm.spi.DailyMemoryStore;
import com.flyfish.agent.agent.common.longterm.spi.LongTermMemoryStore;
import com.flyfish.agent.agent.common.stats.SkillStatisticsHook;
import com.flyfish.agent.biz.dal.common.mapper.SkillCallStatsMapper;
import com.flyfish.agent.infrastructure.util.PromptReader;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.agent.Agent;
import io.agentscope.core.formatter.dashscope.DashScopeChatFormatter;
import io.agentscope.core.memory.LongTermMemoryMode;
import io.agentscope.core.memory.autocontext.AutoContextConfig;
import io.agentscope.core.memory.autocontext.AutoContextHook;
import io.agentscope.core.memory.autocontext.AutoContextMemory;
import io.agentscope.core.model.DashScopeChatModel;
import io.agentscope.core.model.EndpointType;
import io.agentscope.core.model.Model;
import io.agentscope.core.skill.SkillBox;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.spring.boot.agui.common.AguiAgentRegistryCustomizer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 主智能体配置，注册 mainAgent 工厂
 *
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
    private final SkillBox skillBox;

    public MainAgentConfig(SkillCallStatsMapper skillCallStatsMapper,
                           SkillBox skillBox) {
        this.skillCallStatsMapper = skillCallStatsMapper;
        this.skillBox = skillBox;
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
    public AguiAgentRegistryCustomizer mainAgentRegistryCustomizer(Model textModel, DailyMemoryStore dailyMemoryStore,
                                                                   LongTermMemoryStore longTermMemoryStore,
                                                                   MemorySwitchService memorySwitchService,
                                                                   Toolkit sharedToolkit) {
        return registry -> registry.registerFactory("mainAgent",
                () -> this.createMainAgent(textModel, dailyMemoryStore, longTermMemoryStore, memorySwitchService, sharedToolkit));
    }

    public Agent createMainAgent(Model textModel, DailyMemoryStore dailyMemoryStore,
                                  LongTermMemoryStore longTermMemoryStore,
                                  MemorySwitchService memorySwitchService,
                                  Toolkit sharedToolkit) {
        // 系统提示词
        String systemPrompt = PromptReader.readPrompt("mainagent/system.md");

        // 智能上下文管理配置
        AutoContextConfig config = AutoContextConfig.builder()
                .msgThreshold(60)
                .lastKeep(40)
                .tokenRatio(0.65)
                .build();
        // 创建智能上下文管理内存
        AutoContextMemory memory = new AutoContextMemory(config, textModel);

        PersistentLongTermMemory longTermMemory =
                PersistentLongTermMemory.builder(dailyMemoryStore, longTermMemoryStore, textModel)
                        .memoryRecordContext(currentMemoryRecordContext())
                        .memorySwitchService(memorySwitchService)
                        .build();

        return ReActAgent.builder()
                .name("mainAgent")
                .sysPrompt(systemPrompt)
                .model(textModel)
                .memory(memory)
                .toolkit(sharedToolkit.copy())
                .skillBox(skillBox)
                .enablePlan()
                .hook(new SafetyGuardHook(getSafetyModel(), safetyAppContext, safetyRefusalText))
                .hook(new AutoContextHook())
                .hook(new SkillStatisticsHook(skillCallStatsMapper, null, "mainAgent", true))
                .maxIters(30)
                .longTermMemory(longTermMemory)
                .longTermMemoryMode(LongTermMemoryMode.STATIC_CONTROL)
                .build();
    }

    private static MemoryRecordContext currentMemoryRecordContext() {
        return MemoryRequestContextHolder.get()
                .map(MemoryRequestContext::toMemoryRecordContext)
                .orElseThrow(() -> new IllegalStateException("MemoryRecordContext is required when building PersistentLongTermMemory"));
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

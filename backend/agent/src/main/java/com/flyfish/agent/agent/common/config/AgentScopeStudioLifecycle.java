package com.flyfish.agent.agent.common.config;

import io.agentscope.core.agent.AgentBase;
import io.agentscope.core.studio.StudioManager;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * AgentScope Studio 可观测性集成生命周期管理
 *
 * <p>初始化 Studio 连接后，移除框架自动注入的阻塞型 StudioMessageHook，
 * 改由主 Agent 以异步方式上报数据，避免流式输出被阻塞。
 *
 * 
 * @since 2026-05-20
 */
@Component
@EnableConfigurationProperties(AgentScopeStudioProperties.class)
public class AgentScopeStudioLifecycle {

    private static final Logger log = LoggerFactory.getLogger(AgentScopeStudioLifecycle.class);

    private final AgentScopeStudioProperties studioProperties;

    public AgentScopeStudioLifecycle(AgentScopeStudioProperties studioProperties) {
        this.studioProperties = studioProperties;
    }

    @PostConstruct
    public void init() {
        if (!studioProperties.isEnabled()) {
            return;
        }
        try {
            StudioManager.init()
                    .studioUrl(studioProperties.getUrl())
                    .tracingUrl(studioProperties.getTracingUrl())
                    .project(studioProperties.getProject())
                    //.runName(studioProperties.getRunName())
                    .initialize()
                    .block();

            // 移除 StudioManager 自动注入的阻塞型系统 hook
            // StudioManager.initialize() 内部会通过 AgentBase.addSystemHook() 注入
            // 一个同步阻塞的 StudioMessageHook，导致流式输出被卡住。
            // 由于 systemHooks 是 private 字段且 StudioMessageHook 用引用比较，
            // 需要通过反射移除。改由 MainAgentConfig.studioHook() 以异步方式上报数据。
            try {
                var field = AgentBase.class.getDeclaredField("systemHooks");
                field.setAccessible(true);
                @SuppressWarnings("unchecked")
                var hooks = (java.util.List<io.agentscope.core.hook.Hook>) field.get(null);
                hooks.removeIf(hook -> hook instanceof io.agentscope.core.studio.StudioMessageHook);
                log.info("Removed blocking StudioMessageHook from system hooks");
            } catch (Exception reflectEx) {
                log.warn("Failed to remove blocking StudioMessageHook: {}", reflectEx.getMessage());
            }

            log.info("AgentScope Studio observability initialized (blocking system hook removed)");
        } catch (Exception e) {
            log.warn("Failed to initialize AgentScope Studio observability: {}", e.getMessage(), e);
        }
    }

    @PreDestroy
    public void shutdown() {
        if (StudioManager.isInitialized()) {
            StudioManager.shutdown();
        }
    }
}

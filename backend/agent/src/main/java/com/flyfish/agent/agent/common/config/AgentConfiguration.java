package com.flyfish.agent.agent.common.config;

import com.flyfish.agent.agent.agui.MyAguiRequestProcessor;
import io.agentscope.core.agui.adapter.AguiAdapterConfig;
import io.agentscope.core.agui.registry.AguiAgentRegistry;
import io.agentscope.spring.boot.agui.common.AguiProperties;
import io.agentscope.spring.boot.agui.common.DefaultAgentResolver;
import io.agentscope.spring.boot.agui.common.ThreadSessionManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Agent 相关公共 Bean 配置，从 Controller 中抽离。
 *
 * 
 * @since 2026-05-20
 */
@Configuration
public class AgentConfiguration {

    @Bean
    public MyAguiRequestProcessor myAguiRequestProcessor(AguiAgentRegistry agentRegistry,
                                                          AguiProperties aguiProperties,
                                                          ObjectProvider<ThreadSessionManager> sessionManagerProvider) {
        AguiAdapterConfig config = AguiAdapterConfig.builder()
                .toolMergeMode(aguiProperties.getDefaultToolMergeMode())
                .runTimeout(aguiProperties.getRunTimeout())
                .emitStateEvents(aguiProperties.isEmitStateEvents())
                .emitToolCallArgs(aguiProperties.isEmitToolCallArgs())
                .enableReasoning(aguiProperties.isEnableReasoning())
                .defaultAgentId(aguiProperties.getDefaultAgentId())
                .build();

        DefaultAgentResolver.Builder resolverBuilder = DefaultAgentResolver.builder().registry(agentRegistry);
        if (aguiProperties.isServerSideMemory()) {
            ThreadSessionManager sessionManager = sessionManagerProvider.getIfAvailable();
            if (sessionManager != null) {
                resolverBuilder.sessionManager(sessionManager).serverSideMemory(true);
            }
        }

        return MyAguiRequestProcessor.builder()
                .agentResolver(resolverBuilder.build())
                .config(config)
                .build();
    }
}

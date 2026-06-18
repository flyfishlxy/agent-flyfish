package com.flyfish.agent.web.config;

import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Hooks;

/**
 * 确保 tracing 上下文在 Reactor 异步边界间正确传播。
 *
 * 
 * @since 2026-05-20
 */
@Configuration
public class ReactorTracingConfig {

    @PostConstruct
    public void enableReactorContextPropagation() {
        Hooks.enableAutomaticContextPropagation();
    }
}

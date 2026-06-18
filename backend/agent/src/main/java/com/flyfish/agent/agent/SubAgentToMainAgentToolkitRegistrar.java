package com.flyfish.agent.agent;

import io.agentscope.core.tool.Toolkit;

/**
 * 子 Agent 配置模块向主 Agent 暴露的注册能力：将本子智能体以 SubAgentTool 形式挂到主 Agent 的 {@link Toolkit} 上。
 *
 * 
 * @since 2026-05-20
 */
@FunctionalInterface
public interface SubAgentToMainAgentToolkitRegistrar {

    void registerTo(Toolkit mainAgentToolkit);
}

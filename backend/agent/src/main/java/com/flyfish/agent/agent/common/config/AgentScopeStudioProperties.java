package com.flyfish.agent.agent.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AgentScope Studio 可观测性配置属性
 *
 * 
 * @since 2026-05-20
 */
@ConfigurationProperties(prefix = "agentflyfish.agentscope.studio")
public class AgentScopeStudioProperties {

    /**
     * 是否启用 Studio 可观测性
     */
    private boolean enabled = false;

    /**
     * Studio 服务 URL
     */
    private String url = "http://localhost:3000";

    /**
     * Tracing 服务 URL（可选）
     */
    private String tracingUrl;

    /**
     * Studio 项目名称
     */
    private String project = "agent-flyfish";

    /**
     * Studio 运行名称（可选）
     */
    private String runName = "";

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getTracingUrl() {
        return tracingUrl;
    }

    public void setTracingUrl(String tracingUrl) {
        this.tracingUrl = tracingUrl;
    }

    public String getProject() {
        return project;
    }

    public void setProject(String project) {
        this.project = project;
    }

    public String getRunName() {
        return runName;
    }

    public void setRunName(String runName) {
        this.runName = runName;
    }
}

package com.flyfish.agent.agent.mcp;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AgentScope 原生 MCP 配置。
 *
 * 
 * @since 2026-05-20
 */
@Data
@ConfigurationProperties(prefix = "agentflyfish.mcp")
public class McpProperties {

    /**
     * 是否启用 AgentScope 原生 MCP 方案。
     */
    private boolean enabled = false;

    /**
     * 默认请求超时（秒）。
     */
    private long timeoutSeconds = 20L;

    /**
     * 默认初始化超时（秒）。
     */
    private long initializationTimeoutSeconds = 30L;

    /**
     * 协议版本白名单。
     */
    private List<String> protocolVersions = new ArrayList<>();

    /**
     * 服务端配置。
     */
    private Map<String, Server> servers = new HashMap<>();

    /**
     * Agent 可访问的 MCP 服务白名单。key 为 agentName，value 为允许访问的 serverName 列表。
     */
    private Map<String, List<String>> agentServers = new HashMap<>();

    @Data
    public static class Server {

        /**
         * 是否启用当前服务端。
         */
        private boolean enabled = true;

        /**
         * 传输类型：streamable-http / sse / stdio。
         */
        private String transport = "streamable-http";

        /**
         * HTTP/SSE 传输使用的 URL，或 stdio 的命令。
         */
        private String target;

        /**
         * stdio 命令参数。
         */
        private List<String> args = new ArrayList<>();

        /**
         * 单服务端请求超时（秒）。
         */
        private Long timeoutSeconds;

        /**
         * 单服务端初始化超时（秒）。
         */
        private Long initializationTimeoutSeconds;

        /**
         * HTTP Header。
         */
        private Map<String, String> headers = new HashMap<>();

        /**
         * HTTP Query 参数。
         */
        private Map<String, String> queryParams = new HashMap<>();

        /**
         * 工具白名单。
         */
        private List<String> enableTools = new ArrayList<>();

        /**
         * 工具黑名单。
         */
        private List<String> disableTools = new ArrayList<>();

        /**
         * 可选工具组名。
         */
        private String group;

        /**
         * 工具组描述。
         */
        private String groupDescription;

        /**
         * 创建工具组时是否默认激活。
         */
        private Boolean activeGroup;

        /**
         * 协议版本白名单，空则继承全局配置。
         */
        private List<String> protocolVersions = new ArrayList<>();

    }
}

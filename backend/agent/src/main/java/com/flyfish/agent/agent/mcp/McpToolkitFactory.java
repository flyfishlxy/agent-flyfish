package com.flyfish.agent.agent.mcp;

import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.mcp.McpClientBuilder;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 按配置为子智能体注册 AgentScope 2.0 原生 MCP 工具。
 *
 * <p>v2 迁移：废弃手写 {@code AgentTool} 包装（旧 McpAgentTool），改用框架原生
 * {@link Toolkit#registerMcpClient(McpClientWrapper)} —— 内部自动 initialize + listTools，
 * 并注册原生 {@code McpTool}（自带 outputSchema / presetArguments / 元数据透传）。
 *
 * <p>MCP 能力下沉到子智能体（如健管智能体），主智能体不再挂载 MCP。
 *
 * @since 2026-05-20
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class McpToolkitFactory {

    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String TRANSPORT_STREAMABLE_HTTP = "streamable-http";
    private static final String TRANSPORT_HTTP = "http";
    private static final String TRANSPORT_SSE = "sse";
    private static final String TRANSPORT_STDIO = "stdio";

    private final McpProperties properties;
    private final ConcurrentMap<String, McpClientWrapper> clients = new ConcurrentHashMap<>();

    /**
     * 将 agentName 授权范围内的 MCP server 工具注册到目标 Toolkit。
     */
    public void registerTo(Toolkit toolkit, String agentName) {
        if (!properties.isEnabled()) {
            log.info("mcp未启用");
            return;
        }
        Set<String> allowedServers = resolveAllowedServers(agentName);

        properties.getServers().forEach((serverName, server) -> {
            if (!server.isEnabled()) {
                log.info("mcp server未启用, server={}", serverName);
                return;
            }
            if (!isServerAllowedForAgent(serverName, allowedServers)) {
                log.info("mcp server未授权给agent，已跳过, server={}, agent={}", serverName, agentName);
                return;
            }
            try {
                McpClientWrapper client = clients.computeIfAbsent(serverName, ignored -> buildClient(serverName, server));
                Mono.from(toolkit.registerMcpClient(client)).block();
                log.info("mcp工具注册完成, server={}, agent={}", serverName, agentName);
            } catch (Exception e) {
                log.error("mcp server初始化失败，已跳过, server={}, agent={}", serverName, agentName, e);
            }
        });
    }

    /**
     * 列出指定 agent 可用的 MCP 工具信息（仅读取描述，不注册到 Toolkit），供前端展示。
     */
    public List<McpToolInfo> listTools(String agentName) {
        if (!properties.isEnabled()) {
            return List.of();
        }
        Set<String> allowedServers = resolveAllowedServers(agentName);
        List<McpToolInfo> result = new ArrayList<>();

        properties.getServers().forEach((serverName, server) -> {
            if (!server.isEnabled() || !isServerAllowedForAgent(serverName, allowedServers)) {
                return;
            }
            try {
                McpClientWrapper client = clients.computeIfAbsent(serverName, ignored -> buildClient(serverName, server));
                Mono.from(client.initialize()).block();
                for (McpSchema.Tool tool : Mono.from(client.listTools()).block()) {
                    result.add(new McpToolInfo(tool.name(), tool.description() != null ? tool.description() : tool.name(), serverName));
                }
            } catch (Exception e) {
                log.warn("Failed to list MCP tools for server={}: {}", serverName, e.getMessage());
            }
        });

        return result;
    }

    public record McpToolInfo(String name, String description, String server) {}

    @PreDestroy
    public void closeClients() {
        clients.forEach((serverName, client) -> {
            try {
                client.close();
            } catch (Exception e) {
                log.warn("关闭mcp client失败, server={}", serverName, e);
            }
        });
        clients.clear();
    }

    private McpClientWrapper buildClient(String serverName, McpProperties.Server server) {
        McpClientBuilder builder = McpClientBuilder.create(serverName);
        applyTransport(builder, serverName, server);
        applyTimeouts(builder, server);
        applyProtocolVersions(builder, server);
        return builder.buildSync();
    }

    private void applyTransport(McpClientBuilder builder, String serverName, McpProperties.Server server) {
        String transport = normalize(server.getTransport());
        String target = server.getTarget();
        if (target == null || target.isBlank()) {
            throw new IllegalArgumentException("mcp缺少target, server=" + serverName);
        }

        switch (transport) {
            case TRANSPORT_STREAMABLE_HTTP, TRANSPORT_HTTP -> builder.streamableHttpTransport(target);
            case TRANSPORT_SSE -> builder.sseTransport(target);
            case TRANSPORT_STDIO -> builder.stdioTransport(target, server.getArgs().toArray(String[]::new));
            default -> throw new IllegalArgumentException(
                    "mcp不支持的transport, server=" + serverName + ", transport=" + server.getTransport());
        }

        if (!TRANSPORT_STDIO.equals(transport)) {
            applyHeaders(builder, server.getHeaders());
            applyQueryParams(builder, server.getQueryParams());
        }
    }

    private void applyHeaders(McpClientBuilder builder, Map<String, String> headers) {
        if (CollectionUtils.isEmpty(headers)) {
            return;
        }
        headers.forEach((key, value) -> {
            if (key != null && !key.isBlank() && value != null) {
                builder.header(key, resolveHeaderValue(key, value));
            }
        });
    }

    private String resolveHeaderValue(String key, String value) {
        if (!AUTHORIZATION_HEADER.equalsIgnoreCase(key)) {
            return value;
        }
        if (value.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return value;
        }
        return BEARER_PREFIX + value;
    }

    private void applyQueryParams(McpClientBuilder builder, Map<String, String> queryParams) {
        if (CollectionUtils.isEmpty(queryParams)) {
            return;
        }
        queryParams.forEach((key, value) -> {
            if (key != null && !key.isBlank() && value != null) {
                builder.queryParam(key, value);
            }
        });
    }

    private void applyTimeouts(McpClientBuilder builder, McpProperties.Server server) {
        long timeoutSeconds = server.getTimeoutSeconds() == null
                ? properties.getTimeoutSeconds()
                : server.getTimeoutSeconds();
        long initializationTimeoutSeconds = server.getInitializationTimeoutSeconds() == null
                ? properties.getInitializationTimeoutSeconds()
                : server.getInitializationTimeoutSeconds();

        builder.timeout(Duration.ofSeconds(timeoutSeconds));
        builder.initializationTimeout(Duration.ofSeconds(initializationTimeoutSeconds));
    }

    private void applyProtocolVersions(McpClientBuilder builder, McpProperties.Server server) {
        List<String> versions = !CollectionUtils.isEmpty(server.getProtocolVersions())
                ? server.getProtocolVersions()
                : properties.getProtocolVersions();
        if (CollectionUtils.isEmpty(versions)) {
            return;
        }
        List<String> sanitized = new ArrayList<>();
        for (String version : versions) {
            if (version != null && !version.isBlank()) {
                sanitized.add(version.trim());
            }
        }
        if (!sanitized.isEmpty()) {
            builder.protocolVersions(sanitized.toArray(String[]::new));
        }
    }

    private boolean isServerAllowedForAgent(String serverName, Set<String> allowedServers) {
        return allowedServers.contains(serverName);
    }

    private Set<String> resolveAllowedServers(String agentName) {
        if (agentName == null || agentName.isBlank()) {
            return Set.copyOf(properties.getServers().keySet());
        }
        Map<String, List<String>> agentServers = properties.getAgentServers();
        if (CollectionUtils.isEmpty(agentServers)) {
            return Set.copyOf(properties.getServers().keySet());
        }
        List<String> allowedServers = agentServers.get(agentName);
        if (allowedServers == null) {
            return Set.of();
        }
        Set<String> normalizedAllowedServers = new HashSet<>();
        for (String allowedServer : allowedServers) {
            if (allowedServer != null && !allowedServer.isBlank()) {
                normalizedAllowedServers.add(allowedServer.trim());
            }
        }
        return Set.copyOf(normalizedAllowedServers);
    }

    private String normalize(String transport) {
        if (transport == null || transport.isBlank()) {
            return TRANSPORT_STREAMABLE_HTTP;
        }
        return transport.trim().toLowerCase(Locale.ROOT);
    }
}

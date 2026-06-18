package com.flyfish.agent.agent.mcp;

import com.flyfish.agent.infrastructure.util.JackSonUtils;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.tool.mcp.McpClientBuilder;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import reactor.core.publisher.Mono;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 按配置创建 AgentScope 原生 MCP Toolkit。
 *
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
    private static final String PROTOCOL_VERSIONS_METHOD = "protocolVersions";

    private final McpProperties properties;
    private final ConcurrentMap<String, McpClientWrapper> clients = new ConcurrentHashMap<>();

    public void registerTo(Toolkit toolkit) {
        registerTo(toolkit, null);
    }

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
            if (!isServerAllowedForAgent(serverName, agentName, allowedServers)) {
                log.info("mcp server未授权给agent，已跳过, server={}, agent={}", serverName, agentName);
                return;
            }
            log.info("mcp server已授权给agent, server={}, agent={}", serverName, agentName);
            try {
                registerServer(toolkit, serverName, server, agentName);
            }
            catch (Exception e) {
                log.error("mcp server初始化失败，已跳过, server={}, agent={}", serverName, agentName, e);
            }
        });
    }

    /**
     * 列出指定 agent 可用的 MCP 工具信息（不注册到 Toolkit，仅读取描述）
     */
    public List<McpToolInfo> listTools(String agentName) {
        if (!properties.isEnabled()) {
            return List.of();
        }
        Set<String> allowedServers = resolveAllowedServers(agentName);
        List<McpToolInfo> result = new ArrayList<>();

        properties.getServers().forEach((serverName, server) -> {
            if (!server.isEnabled() || !isServerAllowedForAgent(serverName, agentName, allowedServers)) {
                return;
            }
            try {
                McpClientWrapper client = clients.computeIfAbsent(serverName, ignored -> buildClient(serverName, server));
                ensureInitialized(serverName, client);
                List<McpSchema.Tool> tools = Mono.from(client.listTools()).block();
                List<McpSchema.Tool> selectedTools = selectTools(server, tools);
                for (McpSchema.Tool tool : selectedTools) {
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
            }
            catch (Exception e) {
                log.warn("关闭mcp client失败, server={}", serverName, e);
            }
        });
        clients.clear();
    }

    private void registerServer(Toolkit toolkit, String serverName, McpProperties.Server server, String agentName) {
        McpClientWrapper client = clients.computeIfAbsent(serverName, ignored -> buildClient(serverName, server));
        ensureInitialized(serverName, client);
        ensureToolGroup(toolkit, serverName, server);
        List<McpSchema.Tool> tools = Mono.from(client.listTools()).block();
        List<McpSchema.Tool> selectedTools = selectTools(server, tools);
        for (McpSchema.Tool tool : selectedTools) {
            registerAgentTool(toolkit, serverName, server, client, tool);
        }
        log.info("mcp工具注册完成, server={}, agent={}, toolCount={}",
                serverName, agentName, selectedTools.size());
    }

    private void ensureToolGroup(Toolkit toolkit, String serverName, McpProperties.Server server) {
        if (server.getGroup() == null || server.getGroup().isBlank()) {
            return;
        }
        String description = server.getGroupDescription();
        if (description == null || description.isBlank()) {
            description = "MCP tools from server " + serverName;
        }
        boolean active = server.getActiveGroup() == null || server.getActiveGroup();
        toolkit.createToolGroup(server.getGroup(), description, active);
    }

    private List<McpSchema.Tool> selectTools(McpProperties.Server server, List<McpSchema.Tool> tools) {
        if (CollectionUtils.isEmpty(tools)) {
            return List.of();
        }
        Set<String> enableTools = Set.copyOf(server.getEnableTools());
        Set<String> disableTools = Set.copyOf(server.getDisableTools());
        return tools.stream()
                .filter(Objects::nonNull)
                .filter(tool -> shouldRegister(tool.name(), enableTools, disableTools))
                .toList();
    }

    private boolean isServerAllowedForAgent(String serverName, String agentName, Set<String> allowedServers) {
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

    private boolean shouldRegister(String toolName, Set<String> enableTools, Set<String> disableTools) {
        if (toolName == null || toolName.isBlank()) {
            return false;
        }
        if (!disableTools.isEmpty() && disableTools.contains(toolName)) {
            return false;
        }
        return enableTools.isEmpty() || enableTools.contains(toolName);
    }

    private void registerAgentTool(
            Toolkit toolkit,
            String serverName,
            McpProperties.Server server,
            McpClientWrapper client,
            McpSchema.Tool tool) {
        AgentTool agentTool = new McpAgentTool(serverName, client, tool);
        var registration = toolkit.registration().agentTool(agentTool);
        if (server.getGroup() != null && !server.getGroup().isBlank()) {
            registration.group(server.getGroup());
        }
        registration.apply();
    }

    private McpClientWrapper buildClient(String serverName, McpProperties.Server server) {
        McpClientBuilder builder = McpClientBuilder.create(serverName);
        applyTransport(builder, serverName, server);
        applyTimeouts(builder, server);
        applyProtocolVersions(builder, server);
        return Mono.from(builder.buildAsync()).block();
    }

    private void ensureInitialized(String serverName, McpClientWrapper client) {
        if (client.isInitialized()) {
            return;
        }
        Mono.from(client.initialize()).block();
        log.info("mcp client初始化完成, server={}", serverName);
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
            tryApplyProtocolVersions(builder, sanitized);
        }
    }

    private void tryApplyProtocolVersions(McpClientBuilder builder, List<String> versions) {
        try {
            Method method = builder.getClass().getMethod(PROTOCOL_VERSIONS_METHOD, String[].class);
            method.invoke(builder, new Object[]{versions.toArray(String[]::new)});
        }
        catch (NoSuchMethodException e) {
            log.warn("当前AgentScope版本未提供protocolVersions配置，已忽略。versions={}", versions);
        }
        catch (Exception e) {
            throw new IllegalStateException("mcp设置protocolVersions失败", e);
        }
    }

    private String normalize(String transport) {
        if (transport == null || transport.isBlank()) {
            return TRANSPORT_STREAMABLE_HTTP;
        }
        return transport.trim().toLowerCase(Locale.ROOT);
    }

    private record McpAgentTool(String serverName, McpClientWrapper client, McpSchema.Tool tool) implements AgentTool {

            @Override
            public String getName() {
                return tool.name();
            }

            @Override
            public String getDescription() {
                return tool.description() == null ? tool.name() : tool.description();
            }

            @Override
            public Map<String, Object> getParameters() {
                Object schema = tool.inputSchema();
                if (schema == null) {
                    return Map.of();
                }
                Map<String, Object> parameters = JackSonUtils.fromJsonToMap(JackSonUtils.toJson(schema));
                return parameters == null ? Map.of() : parameters;
            }

            @Override
            public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
                Map<String, Object> input = param.getInput() == null ? Map.of() : param.getInput();
                return Mono.from(client.callTool(tool.name(), input))
                        .map(result -> {
                            Map<String, Object> metadata = new LinkedHashMap<>();
                            if (result != null) {
                                if (result.isError() != null) {
                                    metadata.put("isError", result.isError());
                                }
                                if (result.meta() != null && !result.meta().isEmpty()) {
                                    metadata.put("meta", result.meta());
                                }
                            }
                            String toolCallId = param.getToolUseBlock() == null ? null : param.getToolUseBlock().getId();
                            return ToolResultBlock.of(toolCallId, tool.name(), toContentBlocks(result), metadata);
                        })
                        .doOnError(error -> log.error("mcp工具调用失败, server={}, toolName={}", serverName, tool.name(), error));
            }

            private List<ContentBlock> toContentBlocks(McpSchema.CallToolResult result) {
                if (result == null) {
                    return List.of(TextBlock.builder().text("").build());
                }
                Object structuredContent = result.structuredContent();
                if (structuredContent != null) {
                    return List.of(TextBlock.builder().text(JackSonUtils.toJson(structuredContent)).build());
                }
                if (CollectionUtils.isEmpty(result.content())) {
                    return List.of(TextBlock.builder().text("").build());
                }
                List<ContentBlock> blocks = new ArrayList<>();
                for (McpSchema.Content content : result.content()) {
                    if (content instanceof McpSchema.TextContent textContent) {
                        blocks.add(TextBlock.builder().text(textContent.text()).build());
                    }
                }
                if (!blocks.isEmpty()) {
                    return blocks;
                }
                return List.of(TextBlock.builder().text(JackSonUtils.toJson(result.content())).build());
            }
        }
}

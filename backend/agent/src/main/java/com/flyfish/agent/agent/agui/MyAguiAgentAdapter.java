/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.flyfish.agent.agent.agui;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.flyfish.agent.infrastructure.util.JackSonUtils;
import io.agentscope.core.agent.Agent;
import io.agentscope.core.agent.Event;
import io.agentscope.core.agent.EventType;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.agent.StreamOptions;
import io.agentscope.core.agui.adapter.AguiAdapterConfig;
import io.agentscope.core.agui.converter.AguiMessageConverter;
import io.agentscope.core.agui.event.AguiEvent;
import io.agentscope.core.agui.model.RunAgentInput;
import io.agentscope.core.message.*;
import io.agentscope.core.util.JsonException;
import io.agentscope.core.util.JsonUtils;
import io.agentscope.harness.agent.HarnessAgent;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.util.*;

/**
 * AG-UI 协议适配器，将 AgentScope Agent 的事件流转换为 AG-UI 协议事件
 *
 * 
 * @since 2026-05-20
 */
@Slf4j
public class MyAguiAgentAdapter {

    private final Agent agent;
    private final AguiAdapterConfig config;
    private final AguiMessageConverter messageConverter;

    /**
     * Creates a new AguiAgentAdapter.
     *
     * @param agent The agent to adapt
     * @param config The adapter configuration
     */
    public MyAguiAgentAdapter(Agent agent, AguiAdapterConfig config) {
        this.agent = Objects.requireNonNull(agent, "agent cannot be null");
        this.config = Objects.requireNonNull(config, "config cannot be null");
        this.messageConverter = new AguiMessageConverter();
    }

    /**
     * Run the agent with AG-UI protocol input.
     *
     * <p>This method converts the input messages, invokes the agent's streaming API,
     * and emits AG-UI protocol events.
     *
     * @param input         The AG-UI run input
     * @param streamContent
     * @return A Flux of AG-UI events
     */
    public Flux<AguiEvent> run(RunAgentInput input, AgentStreamContent streamContent) {
        String threadId = input.getThreadId();
        String runId = input.getRunId();

        // Convert AG-UI messages to AgentScope messages
        List<Msg> msgs = messageConverter.toMsgList(input.getMessages());
        streamContent.addMsg(msgs);

        // Create stream options - use incremental mode for true streaming
        StreamOptions options =
                StreamOptions.builder().eventTypes(EventType.ALL).incremental(true).build();

        // Track state for event conversion
        EventConversionState state = new EventConversionState(threadId, runId);

        // v2：Agent 完全无状态，需显式传递 RuntimeContext 指定 sessionId / userId
        RuntimeContext runtimeContext = new RuntimeContext.Builder()
                .sessionId(threadId)
                .userId(streamContent.getUserId())
                .build();

        Flux<AguiEvent> aguiEventFlux = null;
        if (agent instanceof HarnessAgent harnessAgent) {
            aguiEventFlux = harnessAgent.stream(msgs, options, runtimeContext)
                    .concatMapIterable(event -> convertEvent2(event, state, streamContent));
        }
        if (aguiEventFlux == null) {
            throw new IllegalArgumentException("Agent is not an instance of HarnessAgent");
        }

        return Flux.concat(
                        // Emit RUN_STARTED
                        Flux.just(new AguiEvent.RunStarted(threadId, runId)),
                        // Stream agent events and convert to AG-UI events
                        // Use concatMapIterable to preserve strict event ordering
                        aguiEventFlux,
                        // Emit any pending end events and RUN_FINISHED
                        Flux.defer(() -> finishRun(state)))
                .onErrorResume(
                        error -> {
                            if (isStreamEofError(error)) {
                                // DashScope 流式响应连接提前关闭（EOF/chunked 编码错误），
                                // 已接收的内容通常是完整的，视为正常流结束，发送 pending end 事件 + RunFinished
                                log.warn("DashScope stream connection closed prematurely (EOF), treating as normal completion. threadId={}", threadId);
                                return finishRun(state);
                            }
                            // On error, emit RawEvent with error info followed by RunFinished
                            String errorMessage =
                                    error.getMessage() != null
                                            ? error.getMessage()
                                            : error.getClass().getSimpleName();
                            return Flux.just(
                                    new AguiEvent.Raw(
                                            threadId, runId, Map.of("error", errorMessage)),
                                    new AguiEvent.RunFinished(threadId, runId));
                        });
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String REPORT_SUBAGENT_PROGRESS = "report_subagent_progress";

    /**
     * 判断异常是否为 DashScope 流式响应连接提前关闭导致的 EOF/chunked 编码错误。
     * 这类错误通常意味着服务端已完成数据发送但未发送正确的 chunked 终止符，
     * 已接收的内容是完整的，应视为正常流结束而非错误。
     */
    private static boolean isStreamEofError(Throwable error) {
        if (error == null) return false;
        String msg = error.getMessage();
        if (msg != null && (msg.contains("chunked transfer encoding") || msg.contains("READING_LENGTH"))) {
            return true;
        }
        if (error instanceof IOException && error.getClass().getSimpleName().equals("EOFException")) {
            return true;
        }
        // 递归检查 cause 链
        Throwable cause = error.getCause();
        while (cause != null && cause != error) {
            String causeMsg = cause.getMessage();
            if (causeMsg != null && (causeMsg.contains("chunked transfer encoding") || causeMsg.contains("READING_LENGTH"))) {
                return true;
            }
            if (cause instanceof IOException && cause.getClass().getSimpleName().equals("EOFException")) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    /**
     * 增强版事件转换方法：同时处理常规 AG-UI 事件和子智能体事件。
     *
     * <p>处理逻辑：
     * <ul>
     *   <li>REASONING 事件：转换 TextBlock、ThinkingBlock、ToolUseBlock 为对应的 AG-UI 事件</li>
     *   <li>TOOL_RESULT 事件：转换为 ToolCallResult 事件，并提取子智能体事件（如果存在）</li>
     *   <li>子智能体事件：从 TOOL_RESULT 的 metadata 中提取并转换为 RAW 事件</li>
     * </ul>
     *
     * @param event         主智能体收到的 AgentScope 事件
     * @param state         事件转换状态
     * @param streamContent
     * @return AG-UI 事件列表
     */
    private List<AguiEvent> convertEvent2(Event event, EventConversionState state, AgentStreamContent streamContent) {
        log.info("convertEvent2:{}", JackSonUtils.toJson(event));
        List<AguiEvent> events = new ArrayList<>();
        Msg msg = event.getMessage();
        streamContent.addMsg(event);
        EventType type = event.getType();

        if (type == EventType.REASONING) {
            // Handle reasoning events - convert to text messages and tool calls
            for (ContentBlock block : msg.getContent()) {
                if (block instanceof TextBlock textBlock) {
                    String text = textBlock.getText();
                    if (text != null && !text.isEmpty()) {
                        String messageId = msg.getId();

                        // Start message if not started
                        if (!state.hasStartedMessage(messageId)) {
                            events.add(
                                    new AguiEvent.TextMessageStart(
                                            state.threadId, state.runId, messageId, "assistant"));
                            state.startMessage(messageId);
                        }

                        if (!event.isLast()) {
                            // In incremental mode, text is already the delta
                            events.add(
                                    new AguiEvent.TextMessageContent(
                                            state.threadId, state.runId, messageId, text));
                        } else {
                            // End message if this is the last event
                            if (!state.hasEndedMessage(messageId)) {
                                events.add(
                                        new AguiEvent.TextMessageEnd(
                                                state.threadId, state.runId, messageId));
                                state.endMessage(messageId);
                            }
                        }
                    }
                } else if (block instanceof ThinkingBlock thinkingBlock) {
                    // Handle thinking blocks - convert to REASONING_* events (only if enabled)
                    if (config.isEnableReasoning()) {
                        String thinking = thinkingBlock.getThinking();
                        if (thinking != null && !thinking.isEmpty()) {
                            String messageId = msg.getId();

                            // Start reasoning message if not started
                            if (!state.hasStartedReasoningMessage(messageId)) {
                                events.add(
                                        new AguiEvent.ReasoningMessageStart(
                                                state.threadId,
                                                state.runId,
                                                messageId,
                                                "assistant"));
                                state.startReasoningMessage(messageId);
                            }

                            if (!event.isLast()) {
                                // In incremental mode, thinking is already the delta
                                events.add(
                                        new AguiEvent.ReasoningMessageContent(
                                                state.threadId, state.runId, messageId, thinking));
                            } else {
                                // End reasoning message if this is the last event
                                events.add(
                                        new AguiEvent.ReasoningMessageEnd(
                                                state.threadId, state.runId, messageId));
                                state.endReasoningMessage(messageId);
                            }
                        }
                    }
                } else if (block instanceof ToolUseBlock toolUse) {
                    // End any active text message before starting tool call
                    if (state.hasActiveTextMessage()) {
                        String activeMessageId = state.getCurrentTextMessageId();
                        events.add(
                                new AguiEvent.TextMessageEnd(
                                        state.threadId, state.runId, activeMessageId));
                        state.endMessage(activeMessageId);
                    }

                    // Emit tool call start
                    String toolCallId = toolUse.getId();
                    if (toolCallId == null) {
                        toolCallId = UUID.randomUUID().toString();
                    }

                    if (!state.hasStartedToolCall(toolCallId)) {
                        events.add(
                                new AguiEvent.ToolCallStart(
                                        state.threadId,
                                        state.runId,
                                        toolCallId,
                                        toolUse.getName()));
                        state.startToolCall(toolCallId);
                    }

                    // Emit tool call args if enabled
                    if (config.isEmitToolCallArgs() && !event.isLast()) {
                        String args = toolUse.getContent();
                        if (args != null && !args.isEmpty()) {
                            events.add(
                                    new AguiEvent.ToolCallArgs(
                                            state.threadId, state.runId, toolCallId, args));
                        }
                    }
                }
            }
        } else if (type == EventType.TOOL_RESULT) {
            // Handle tool results
            for (ContentBlock block : msg.getContent()) {
                if (block instanceof ToolResultBlock toolResult) {
                    // 先检查是否包含子智能体事件
                    Map<String, Object> blockMetadata = toolResult.getMetadata();
                    boolean hasSubAgentEvent = blockMetadata != null && blockMetadata.containsKey("subagent_event");

                    // 只有在 isLast=true 或包含子智能体事件时才处理
                    if (event.isLast() || hasSubAgentEvent) {
                        String toolCallId = toolResult.getId();

                        // 只有在 isLast=true 时才输出常规的 ToolCallResult 事件
                        if (event.isLast()) {
                            String result = extractToolResultText(toolResult);

                            boolean hasStarted = state.hasStartedToolCall(toolCallId);
                            if (!hasStarted) {
                                events.add(
                                        new AguiEvent.ToolCallStart(
                                                state.threadId, state.runId, toolCallId, "unknown"));
                                state.startToolCall(toolCallId);
                            }

                            // Ensure ToolCallEnd is emitted to close arguments phase
                            events.add(new AguiEvent.ToolCallEnd(state.threadId, state.runId, toolCallId));

                            events.add(
                                    new AguiEvent.ToolCallResult(
                                            state.threadId,
                                            state.runId,
                                            toolCallId,
                                            result,
                                            "tool",
                                            msg.getId()));
                            state.endToolCall(toolCallId);
                        }

                        // 提取并处理子智能体事件（如果存在）
                        if (hasSubAgentEvent) {
                            extractSubAgentEvents(events, state, toolResult);
                        }
                    }
                }
            }
        }

        return events;
    }

    /**
     * 从 ToolResultBlock 的 metadata 中提取子智能体事件并转换为 RAW 事件。
     */
    private void extractSubAgentEvents(List<AguiEvent> events, EventConversionState state,
                                       ToolResultBlock toolResult) {
        Map<String, Object> blockMetadata = toolResult.getMetadata();
        if (blockMetadata == null || !blockMetadata.containsKey("subagent_event")) {
            return;
        }
        String toolCallId = toolResult.getId();
        String subAgentName = (String) blockMetadata.getOrDefault("subagent_name", "");
        String mainAgentSubAgentToolName = toolResult.getName();

        // 解析 subagent_event
        Object subagentEventObj = blockMetadata.get("subagent_event");
        JsonNode subagentEvent;
        try {
            if (subagentEventObj instanceof String str) {
                subagentEvent = MAPPER.readTree(str);
            } else {
                subagentEvent = MAPPER.valueToTree(subagentEventObj);
            }
        } catch (Exception e) {
            log.debug("解析 subagent_event 失败: {}", e.getMessage());
            return;
        }

        String subEventType = subagentEvent.has("type") ? subagentEvent.get("type").asText() : "";
        boolean isLast = subagentEvent.has("isLast") && subagentEvent.get("isLast").asBoolean();
        JsonNode subMessage = subagentEvent.has("message") ? subagentEvent.get("message") : null;
        JsonNode subMessageId = subagentEvent.has("messageId") ? subagentEvent.get("messageId") : null;

        if (subMessage == null) {
            return;
        }

        JsonNode contentArray = subMessage.has("content") ? subMessage.get("content") : null;
        if (contentArray == null || !contentArray.isArray()) {
            return;
        }

        switch (subEventType) {
            case "REASONING" -> handleSubAgentReasoning(
                    events, state, contentArray, isLast, subAgentName, mainAgentSubAgentToolName, toolCallId, subMessageId);
            case "TOOL_RESULT" -> handleSubAgentToolResult(
                    events, state, contentArray, subAgentName, mainAgentSubAgentToolName, toolCallId, subMessageId);
            case "AGENT_RESULT" -> handleSubAgentResult(
                    events, state, contentArray, subAgentName, mainAgentSubAgentToolName, toolCallId, subMessageId);
            default -> { /* 忽略未知类型 */ }
        }
    }

    /**
     * 处理子智能体 REASONING 事件：tool_use 和 text 块。
     */
    private void handleSubAgentReasoning(List<AguiEvent> events, EventConversionState state,
                                         JsonNode contentArray, boolean isLast,
                                         String subAgentName, String mainAgentSubAgentToolName, String sourceToolCallId, JsonNode subMessageId) {
        if (!isLast) {
            // 非最终事件（增量流式片段），不输出 RAW 事件
            return;
        }

        for (JsonNode contentBlock : contentArray) {
            String blockType = contentBlock.has("type") ? contentBlock.get("type").asText() : "";

            if ("tool_use".equals(blockType)) {
                String toolName = contentBlock.has("name") ? contentBlock.get("name").asText() : "unknown";
                String toolCallId = contentBlock.has("id") ? contentBlock.get("id").asText() : "";
                String args = contentBlock.has("content") ? contentBlock.get("content").asText() : "{}";

                // 跳过 __fragment__ 类型（流式增量片段）
                if ("__fragment__".equals(toolName)) {
                    continue;
                }

                // 输出 subagent_event(tool_use)
                ObjectNode eventData = MAPPER.createObjectNode();
                eventData.put("type", "tool_use");
                eventData.put("toolName", toolName);
                eventData.put("mainAgentSubAgentToolName", mainAgentSubAgentToolName);
                eventData.put("toolCallId", toolCallId);
                eventData.put("args", args);

                events.add(new AguiEvent.Raw(state.threadId, state.runId,
                        Map.of("type", "subagent_event",
                                "name", subAgentName,
                                "sourceToolCallId", sourceToolCallId,
                                "messageId",subMessageId,
                                "eventData", eventData.toString())));

                // 如果是 report_subagent_progress，额外输出 subagent_progress 事件
                if (REPORT_SUBAGENT_PROGRESS.equals(toolName)) {
                    String stage = extractStageFromArgs(args);
                    if (stage != null && !stage.isEmpty()) {
                        events.add(new AguiEvent.Raw(state.threadId, state.runId,
                                Map.of("type", "subagent_progress",
                                        "name", subAgentName,
                                        "sourceToolCallId", sourceToolCallId,
                                        "messageId",subMessageId,
                                        "stage", stage)));
                    }
                }
            } else if ("text".equals(blockType)) {
                String text = contentBlock.has("text") ? contentBlock.get("text").asText() : "";
                if (!text.isEmpty()) {
                    // 输出 subagent_event(text)
                    ObjectNode eventData = MAPPER.createObjectNode();
                    eventData.put("type", "text");
                    eventData.put("content", text);
                    eventData.put("mainAgentSubAgentToolName", mainAgentSubAgentToolName);

                    events.add(new AguiEvent.Raw(state.threadId, state.runId,
                            Map.of("type", "subagent_event",
                                    "name", subAgentName,
                                    "sourceToolCallId", sourceToolCallId,
                                    "messageId",subMessageId,
                                    "eventData", eventData.toString())));
                }
            }
        }
    }

    /**
     * 处理子智能体 TOOL_RESULT 事件。
     */
    private void handleSubAgentToolResult(List<AguiEvent> events, EventConversionState state,
                                          JsonNode contentArray, String subAgentName,
                                          String mainAgentSubAgentToolName, String sourceToolCallId, JsonNode subMessageId) {
        for (JsonNode contentBlock : contentArray) {
            String blockType = contentBlock.has("type") ? contentBlock.get("type").asText() : "";
            if (!"tool_result".equals(blockType)) {
                continue;
            }

            String toolCallId = contentBlock.has("id") ? contentBlock.get("id").asText() : "";
            String content = extractToolResultContent(contentBlock);

            ObjectNode eventData = MAPPER.createObjectNode();
            eventData.put("type", "tool_result");
            eventData.put("mainAgentSubAgentToolName", mainAgentSubAgentToolName);
            eventData.put("toolCallId", toolCallId);
            if (content != null) {
                eventData.put("content", content);
            }

            events.add(new AguiEvent.Raw(state.threadId, state.runId,
                    Map.of("type", "subagent_event",
                            "name", subAgentName,
                            "sourceToolCallId", sourceToolCallId,
                            "messageId",subMessageId,
                            "eventData", eventData.toString())));
        }
    }

    /**
     * 处理子智能体 AGENT_RESULT 事件（最终回复）。
     */
    private void handleSubAgentResult(List<AguiEvent> events, EventConversionState state,
                                      JsonNode contentArray, String subAgentName,
                                      String mainAgentSubAgentToolName, String sourceToolCallId, JsonNode subMessageId) {
        StringBuilder fullText = new StringBuilder();
        for (JsonNode contentBlock : contentArray) {
            String blockType = contentBlock.has("type") ? contentBlock.get("type").asText() : "";
            if ("text".equals(blockType)) {
                String text = contentBlock.has("text") ? contentBlock.get("text").asText() : "";
                if (!text.isEmpty()) {
                    if (fullText.length() > 0) {
                        fullText.append("\n");
                    }
                    fullText.append(text);
                }
            }
        }

        if (fullText.length() > 0) {
            ObjectNode eventData = MAPPER.createObjectNode();
            eventData.put("type", "text");
            eventData.put("content", fullText.toString());
            eventData.put("mainAgentSubAgentToolName", mainAgentSubAgentToolName);

            events.add(new AguiEvent.Raw(state.threadId, state.runId,
                    Map.of("type", "subagent_result",
                            "name", subAgentName,
                            "sourceToolCallId", sourceToolCallId,
                            "messageId",subMessageId,
                            "eventData", eventData.toString())));
        }
    }

    /**
     * 从 report_subagent_progress 的参数中提取 stage 字段。
     */
    private String extractStageFromArgs(String args) {
        if (args == null || args.isEmpty()) {
            return null;
        }
        try {
            JsonNode argsNode = MAPPER.readTree(args);
            if (argsNode.has("stage")) {
                return argsNode.get("stage").asText();
            }
        } catch (Exception e) {
            log.debug("解析 report_subagent_progress args 失败: {}", e.getMessage());
        }
        return null;
    }

    /**
     * 从 tool_result 内容块中提取文本结果。
     */
    private String extractToolResultContent(JsonNode toolResultBlock) {
        JsonNode output = toolResultBlock.has("output") ? toolResultBlock.get("output") : null;
        if (output == null || !output.isArray() || output.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode item : output) {
            if ("text".equals(item.has("type") ? item.get("type").asText() : "")) {
                String text = item.has("text") ? item.get("text").asText() : "";
                if (!text.isEmpty()) {
                    if (sb.length() > 0) {
                        sb.append("\n");
                    }
                    sb.append(text);
                }
            }
        }
        return sb.length() > 0 ? sb.toString() : null;
    }

    /**
     * Finish the run by emitting any pending end events and RUN_FINISHED.
     *
     * @param state The conversion state
     * @return Flux of final events
     */
    private Flux<AguiEvent> finishRun(EventConversionState state) {
        List<AguiEvent> events = new ArrayList<>();

        // End any messages that weren't properly ended
        for (String messageId : state.getStartedMessages()) {
            if (!state.hasEndedMessage(messageId)) {
                events.add(new AguiEvent.TextMessageEnd(state.threadId, state.runId, messageId));
            }
        }

        // End any tool calls that weren't properly ended
        for (String toolCallId : state.getStartedToolCalls()) {
            if (!state.hasEndedToolCall(toolCallId)) {
                events.add(new AguiEvent.ToolCallEnd(state.threadId, state.runId, toolCallId));
            }
        }

        // End any reasoning messages that weren't properly ended
        for (String messageId : state.getStartedReasoningMessages()) {
            if (!state.hasEndedReasoningMessage(messageId)) {
                events.add(
                        new AguiEvent.ReasoningMessageEnd(state.threadId, state.runId, messageId));
            }
        }

        // Emit RUN_FINISHED
        events.add(new AguiEvent.RunFinished(state.threadId, state.runId));

        return Flux.fromIterable(events);
    }

    /**
     * Extract text content from a tool result block.
     *
     * @param toolResult The tool result block
     * @return The text content, or null if not present
     */
    private String extractToolResultText(ToolResultBlock toolResult) {
        if (toolResult.getOutput() == null || toolResult.getOutput().isEmpty()) {
            return null;
        }

        StringBuilder sb = new StringBuilder();
        for (ContentBlock output : toolResult.getOutput()) {
            if (output instanceof TextBlock textBlock) {
                if (sb.length() > 0) {
                    sb.append("\n");
                }
                sb.append(textBlock.getText());
            }
        }

        return sb.length() > 0 ? sb.toString() : null;
    }

    /**
     * Serialize tool arguments to JSON string.
     *
     * @param input The tool input map
     * @return JSON string representation
     */
    private String serializeToolArgs(Map<String, Object> input) {
        if (input == null || input.isEmpty()) {
            return "{}";
        }
        try {
            return JsonUtils.getJsonCodec().toJson(input);
        } catch (JsonException e) {
            return "{}";
        }
    }

    /**
     * State tracker for event conversion.
     * Uses LinkedHashSet to preserve insertion order for proper event sequencing.
     */
    private static class EventConversionState {
        final String threadId;
        final String runId;
        private final Set<String> startedMessages = new LinkedHashSet<>();
        private final Set<String> endedMessages = new LinkedHashSet<>();
        private final Set<String> startedToolCalls = new LinkedHashSet<>();
        private final Set<String> endedToolCalls = new LinkedHashSet<>();
        private final Set<String> startedReasoningMessages = new LinkedHashSet<>();
        private final Set<String> endedReasoningMessages = new LinkedHashSet<>();
        private String currentTextMessageId = null;

        EventConversionState(String threadId, String runId) {
            this.threadId = threadId;
            this.runId = runId;
        }

        boolean hasStartedMessage(String messageId) {
            return startedMessages.contains(messageId);
        }

        void startMessage(String messageId) {
            startedMessages.add(messageId);
            currentTextMessageId = messageId;
        }

        void endMessage(String messageId) {
            endedMessages.add(messageId);
            if (messageId.equals(currentTextMessageId)) {
                currentTextMessageId = null;
            }
        }

        boolean hasEndedMessage(String messageId) {
            return endedMessages.contains(messageId);
        }

        String getCurrentTextMessageId() {
            return currentTextMessageId;
        }

        boolean hasActiveTextMessage() {
            return currentTextMessageId != null && !hasEndedMessage(currentTextMessageId);
        }

        Set<String> getStartedMessages() {
            return startedMessages;
        }

        boolean hasStartedToolCall(String toolCallId) {
            return startedToolCalls.contains(toolCallId);
        }

        void startToolCall(String toolCallId) {
            startedToolCalls.add(toolCallId);
        }

        void endToolCall(String toolCallId) {
            endedToolCalls.add(toolCallId);
        }

        boolean hasEndedToolCall(String toolCallId) {
            return endedToolCalls.contains(toolCallId);
        }

        Set<String> getStartedToolCalls() {
            return startedToolCalls;
        }

        boolean hasStartedReasoningMessage(String messageId) {
            return startedReasoningMessages.contains(messageId);
        }

        void startReasoningMessage(String messageId) {
            startedReasoningMessages.add(messageId);
        }

        void endReasoningMessage(String messageId) {
            endedReasoningMessages.add(messageId);
        }

        boolean hasEndedReasoningMessage(String messageId) {
            return endedReasoningMessages.contains(messageId);
        }

        Set<String> getStartedReasoningMessages() {
            return startedReasoningMessages;
        }
    }
}

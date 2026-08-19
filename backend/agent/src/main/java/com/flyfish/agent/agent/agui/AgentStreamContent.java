package com.flyfish.agent.agent.agui;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flyfish.agent.infrastructure.util.JackSonUtils;
import io.agentscope.core.agent.Event;
import io.agentscope.core.agent.EventType;
import io.agentscope.core.message.*;
import io.agentscope.core.model.ChatUsage;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * 智能体流式事件内容收集器，负责收集流式增量事件并合并为完整消息列表。
 * <p>
 * 支持递归合并子智能体事件：TOOL_RESULT 消息的 metadata 中可能嵌套 subagent_event，
 * 子智能体事件遵循相同的流式协议（增量片段 + isLast=true 完整消息），
 * 且子智能体可能继续调用子智能体（递归嵌套）。
 *
 * 
 * @since 2026-05-20
 **/
@Slf4j
@Getter
public class AgentStreamContent {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private String threadId;
    private String runId;
    private String userId;
    /** 按接收顺序存储所有增量消息 */
    private List<Msg> msgList = new ArrayList<>(5000);
    /** messageId -> isLast=true 时的完整消息 */
    private Map<String, Msg> lastMsgMap = new HashMap<>(300);
    /** toolCallId -> 对应的 TOOL_RESULT 消息 */
    private Map<String, Msg> toolResultMap = new HashMap<>(300);
    /**
     * 子智能体流式内容收集器：tool_call_id -> subagent_session_id -> AgentStreamContent
     * <p>
     * 每个子智能体会话有独立的收集器，支持递归嵌套
     */
    private Map<String, Map<String, SubEventDetailInfo>> subAgentContents = new LinkedHashMap<>();

    private Set<String> subMsgIds = new HashSet<>(1000);

    public AgentStreamContent(String threadId, String runId, String userId) {
        this.threadId = threadId;
        this.runId = runId;
        this.userId = userId;
    }

    /**
     * 添加主智能体事件。
     * <p>
     * 如果是 TOOL_RESULT 类型且 metadata 中包含 subagent_event，
     * 会递归提取子智能体事件并分发到对应的子智能体收集器中。
     */
    public void addMsg(Event event) {
        Msg message = event.getMessage();
        if (event.isLast()) {
            lastMsgMap.put(event.getMessageId(), message);
        }
        msgList.add(message);

        // 提取子智能体事件
        if (event.getType() == EventType.TOOL_RESULT && message.getContent() != null) {
            for (ContentBlock block : message.getContent()) {
                if (block instanceof ToolResultBlock toolResultBlock) {
                    extractAndDispatchSubAgentEvent(toolResultBlock, message.getId());
                }
            }
        }
    }

    public void addMsg(List<Msg> msgs) {
        for (Msg msg : msgs) {
            lastMsgMap.put(msg.getId(), msg);
            msgList.add(msg);
            for (ContentBlock block : msg.getContent()) {
                if (block instanceof ToolResultBlock toolResultBlock) {
                    extractAndDispatchSubAgentEvent(toolResultBlock, msg.getId());
                }
            }
        }
    }




    /**
     * 从 ToolResultBlock 的 metadata 中提取子智能体事件，分发到对应的子智能体收集器。
     * <p>
     * 子智能体事件结构：
     * <pre>
     * metadata: {
     *   "subagent_event": { "type": "REASONING|TOOL_RESULT|AGENT_RESULT", "message": {...}, "isLast": bool, "messageId": "..." },
     *   "subagent_session_id": "...",
     *   "subagent_name": "...",
     *   "subagent_id": "..."
     * }
     * </pre>
     * 子智能体的 TOOL_RESULT 事件可能继续嵌套更深层的子智能体事件（递归）。
     */
    private void extractAndDispatchSubAgentEvent(ToolResultBlock toolResultBlock, String eventMsgId) {
        Map<String, Object> metadata = toolResultBlock.getMetadata();
        if (metadata == null || !metadata.containsKey("subagent_event")) {
            return;
        }
        if (StringUtils.isNotBlank(eventMsgId)) {
            subMsgIds.add(eventMsgId);
        }
        String sessionId = (String) metadata.getOrDefault("subagent_session_id", "");
        String subAgentName = (String) metadata.getOrDefault("subagent_name", "");
        if (sessionId == null || sessionId.isEmpty()) {
            return;
        }

        // 获取或创建子智能体收集器
        Map<String, SubEventDetailInfo> stringAgentStreamContentMap = subAgentContents.get(toolResultBlock.getId());
        if (Objects.isNull(stringAgentStreamContentMap)) {
            stringAgentStreamContentMap = new HashMap<>();
            subAgentContents.put(toolResultBlock.getId(), stringAgentStreamContentMap);
        }
        SubEventDetailInfo subEventDetailInfo = stringAgentStreamContentMap.computeIfAbsent(sessionId,
                k -> new SubEventDetailInfo(toolResultBlock.getId(), toolResultBlock.getName(), subAgentName, sessionId, new AgentStreamContent(sessionId, subAgentName, userId)));
        AgentStreamContent subContent = subEventDetailInfo.getAgentStreamContent();
        // 解析 subagent_event
        JsonNode subagentEvent = parseSubAgentEvent(metadata.get("subagent_event"));
        if (subagentEvent == null) {
            return;
        }

        String subEventType = subagentEvent.has("type") ? subagentEvent.get("type").asText() : "";
        boolean isLast = subagentEvent.has("isLast") && subagentEvent.get("isLast").asBoolean();
        JsonNode subMessage = subagentEvent.has("message") ? subagentEvent.get("message") : null;
        String messageId = subagentEvent.has("messageId") ? subagentEvent.get("messageId").asText() : null;

        if (subMessage == null || messageId == null) {
            return;
        }

        // 将子智能体事件转换为 Msg 并添加到子智能体收集器
        Msg subMsg = parseSubAgentMessage(subMessage);
        if (subMsg == null) {
            return;
        }

        // 模拟 Event 的行为：添加到子智能体收集器
        if (isLast) {
            subContent.lastMsgMap.put(messageId, subMsg);
        }
        subContent.msgList.add(subMsg);

        // 递归处理：如果子智能体的 TOOL_RESULT 也包含嵌套的子智能体事件
        if ("TOOL_RESULT".equals(subEventType) && subMsg.getContent() != null) {
            for (ContentBlock block : subMsg.getContent()) {
                if (block instanceof ToolResultBlock nestedToolResult) {
                    subContent.extractAndDispatchSubAgentEvent(nestedToolResult, messageId);
                }
            }
        }
    }









    /**
     * 将收集到的流式增量事件合并为完整的消息列表。
     * <p>
     * 合并逻辑：
     * <ul>
     *   <li>优先使用 isLast=true 时的完整消息</li>
     *   <li>对于未收到 isLast=true 的消息，手动拼接增量片段</li>
     *   <li>TOOL_RESULT 中嵌套的 subagent_event 会递归合并到对应子智能体的 AgentStreamContent 中</li>
     *   <li>按消息在流中首次出现的顺序排列</li>
     * </ul>
     *
     * @return 合并后的完整消息列表，按首次出现顺序排列
     */
    public List<Msg> mergeMsg() {
        List<Msg> result = new ArrayList<>();
        Set<String> processedIds = new HashSet<>();
        List<String> orderedIds = new ArrayList<>();

        // 确定消息出现顺序
        for (Msg msg : msgList) {
            String id = msg.getId();
            if (id != null && !processedIds.contains(id)) {
                processedIds.add(id);
                orderedIds.add(id);
            }
        }

        // 按顺序合并每个 messageId 的消息
        for (String msgId : orderedIds) {
            if (subMsgIds.contains(msgId)) {
                continue;
            }
            Msg mergedMsg = lastMsgMap.get(msgId);
            if (mergedMsg != null) {
                result.add(mergedMsg);
                indexToolResults(mergedMsg);
            } else {
                Msg manualMerged = manualMergeFragments(msgId);
                if (manualMerged != null) {
                    result.add(manualMerged);
                    indexToolResults(manualMerged);
                }
            }
        }

        if (!subAgentContents.isEmpty()) {
            for (String toolCallId : subAgentContents.keySet()) {
                Map<String, SubEventDetailInfo> stringAgentStreamContentMap = subAgentContents.get(toolCallId);
                for (String sessionId : stringAgentStreamContentMap.keySet()) {
                    SubEventDetailInfo subEventDetailInfo = stringAgentStreamContentMap.get(sessionId);
                    AgentStreamContent subContent = subEventDetailInfo.agentStreamContent;
                    List<Msg> subMsgs = subContent.mergeMsg();
                    Msg msg = toolResultMap.get(toolCallId);
                    if (Objects.nonNull(msg)) {
                        Map<String, Object> metadata1 = msg.getMetadata();
                        Object toolResultDetailObj = metadata1.get("tool_result_detail");
                        List<Map<String, Object>> toolResultDetail = new ArrayList<>(10);
                        if (Objects.nonNull(toolResultDetailObj)) {
                            toolResultDetail = JackSonUtils.fromJson(JackSonUtils.toJson(toolResultDetailObj), new TypeReference<List<Map<String, Object>>>() {});
                        }
                        ChatUsage chatUsage = sumChatUsage(subMsgs);
                        metadata1.put("toolResultDetail", toolResultDetail);
                        Map<String, Object> toolResultDetailItem = new LinkedHashMap<>();
                        toolResultDetailItem.put("id", toolCallId);
                        toolResultDetailItem.put("name", subEventDetailInfo.getName());
                        toolResultDetailItem.put("agentName", subEventDetailInfo.getSubAgentName());
                        toolResultDetailItem.put("sessionId", sessionId);
                        toolResultDetailItem.put("msgs", subMsgs);
                        if (Objects.nonNull(chatUsage)) {
                            toolResultDetailItem.put("chatUsage", chatUsage);
                        }
                        toolResultDetail.add(toolResultDetailItem);
                    }
                }
            }
        }

        return result;
    }

    private ChatUsage sumChatUsage(List<Msg> subMsgs) {
        if (CollectionUtils.isEmpty(subMsgs)) {
            return null;
        }
        int inputTokens = 0;
        int outputTokens = 0;
        double time = 0;
        for (Msg subMsg : subMsgs) {
            Map<String, Object> metadata = subMsg.getMetadata();
            if (metadata == null) {
                continue;
            }
            Object usage = metadata.get(MessageMetadataKeys.CHAT_USAGE);
            if (Objects.isNull(usage)) {
                continue;
            }
            JsonNode jsonNode = JackSonUtils.readTree(JackSonUtils.toJson(usage));
            if (Objects.nonNull(jsonNode)) {
                int inputTokensTemp = jsonNode.get("inputTokens").asInt();
                int outputTokensTemp = jsonNode.get("outputTokens").asInt();
                double timeTemp = jsonNode.get("time").asDouble();
                inputTokens += inputTokensTemp;
                outputTokens += outputTokensTemp;
                time += timeTemp;
            }
        }
        return ChatUsage.builder()
                .inputTokens(inputTokens)
                .outputTokens(outputTokens)
                .time(BigDecimal.valueOf(time).setScale(3, RoundingMode.HALF_UP).doubleValue())
                .build();
    }


    /**
     * 解析 subagent_event 对象为 JsonNode
     */
    private JsonNode parseSubAgentEvent(Object subagentEventObj) {
        try {
            if (subagentEventObj instanceof String str) {
                return MAPPER.readTree(str);
            } else {
                return MAPPER.valueToTree(subagentEventObj);
            }
        } catch (Exception e) {
            log.debug("解析 subagent_event 失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 将子智能体事件中的 message JSON 解析为 Msg 对象
     */
    private Msg parseSubAgentMessage(JsonNode messageNode) {
        try {
            return MAPPER.treeToValue(messageNode, Msg.class);
        } catch (Exception e) {
            log.debug("解析子智能体 message 失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 手动合并同一 messageId 的所有增量片段。
     * <p>
     * 合并规则：
     * <ul>
     *   <li>ThinkingBlock：将所有 thinking 文本按顺序拼接</li>
     *   <li>TextBlock：将所有 text 文本按顺序拼接</li>
     *   <li>ToolUseBlock（name != "__fragment__"）：作为工具调用的起始块</li>
     *   <li>ToolUseBlock（name == "__fragment__"）：将 content 追加到前一个同 toolCallId 的 ToolUseBlock 的 content 中</li>
     *   <li>ToolResultBlock：直接保留</li>
     * </ul>
     */
    private Msg manualMergeFragments(String msgId) {
        List<Msg> fragments = new ArrayList<>();
        for (Msg msg : msgList) {
            if (msgId.equals(msg.getId())) {
                fragments.add(msg);
            }
        }
        if (fragments.isEmpty()) {
            return null;
        }

        Msg firstMsg = fragments.get(0);

        StringBuilder thinkingBuilder = new StringBuilder();
        StringBuilder textBuilder = new StringBuilder();
        Map<String, StringBuilder> toolUseContentMap = new LinkedHashMap<>();
        Map<String, ToolUseBlock> toolUseBlockMap = new LinkedHashMap<>();
        List<ToolResultBlock> toolResultBlocks = new ArrayList<>();
        String currentToolCallId = null;

        for (Msg fragment : fragments) {
            if (fragment.getContent() == null) {
                continue;
            }
            for (ContentBlock block : fragment.getContent()) {
                if (block instanceof ThinkingBlock thinkingBlock) {
                    String thinking = thinkingBlock.getThinking();
                    if (thinking != null) {
                        thinkingBuilder.append(thinking);
                    }
                } else if (block instanceof TextBlock textBlock) {
                    String text = textBlock.getText();
                    if (text != null) {
                        textBuilder.append(text);
                    }
                } else if (block instanceof ToolUseBlock toolUseBlock) {
                    String toolName = toolUseBlock.getName();
                    String toolId = toolUseBlock.getId();

                    if ("__fragment__".equals(toolName)) {
                        String appendId = (toolId != null) ? toolId : currentToolCallId;
                        if (appendId != null) {
                            toolUseContentMap.computeIfAbsent(appendId, k -> new StringBuilder())
                                    .append(toolUseBlock.getContent() != null ? toolUseBlock.getContent() : "");
                        }
                    } else {
                        currentToolCallId = toolId;
                        if (toolId != null) {
                            toolUseBlockMap.putIfAbsent(toolId, toolUseBlock);
                            toolUseContentMap.computeIfAbsent(toolId, k -> new StringBuilder())
                                    .append(toolUseBlock.getContent() != null ? toolUseBlock.getContent() : "");
                        }
                    }
                } else if (block instanceof ToolResultBlock toolResultBlock) {
                    toolResultBlocks.add(toolResultBlock);
                }
            }
        }

        List<ContentBlock> mergedContent = new ArrayList<>();

        if (thinkingBuilder.length() > 0) {
            mergedContent.add(ThinkingBlock.builder().thinking(thinkingBuilder.toString()).build());
        }
        if (textBuilder.length() > 0) {
            mergedContent.add(TextBlock.builder().text(textBuilder.toString()).build());
        }
        for (Map.Entry<String, ToolUseBlock> entry : toolUseBlockMap.entrySet()) {
            String toolId = entry.getKey();
            ToolUseBlock templateBlock = entry.getValue();
            String mergedToolContent = toolUseContentMap.getOrDefault(toolId, new StringBuilder()).toString();
            mergedContent.add(ToolUseBlock.builder()
                    .id(toolId)
                    .name(templateBlock.getName())
                    .input(templateBlock.getInput())
                    .content(mergedToolContent)
                    .build());
        }
        for (ToolResultBlock trb : toolResultBlocks) {
            mergedContent.add(trb);
        }

        return Msg.builder()
                .id(msgId)
                .name(firstMsg.getName())
                .role(firstMsg.getRole())
                .content(mergedContent)
                .metadata(firstMsg.getMetadata())
                .timestamp(firstMsg.getTimestamp())
                .build();
    }

    /**
     * 从消息中提取 ToolResultBlock，建立 toolCallId -> 消息的映射
     */
    private void indexToolResults(Msg msg) {
        if (msg == null || msg.getContent() == null) {
            return;
        }
        for (ContentBlock block : msg.getContent()) {
            if (block instanceof ToolResultBlock toolResultBlock) {
                toolResultMap.put(toolResultBlock.getId(), msg);
            }
        }
    }



    @Getter
    @Setter
    public static class SubEventDetailInfo {
        private String toolCallId;
        private String name;
        private String subAgentName;
        private String sessionId;
        private AgentStreamContent agentStreamContent;

        public SubEventDetailInfo(String toolCallId, String name, String subAgentName, String sessionId, AgentStreamContent agentStreamContent) {
            this.toolCallId = toolCallId;
            this.name = name;
            this.subAgentName = subAgentName;
            this.sessionId = sessionId;
            this.agentStreamContent = agentStreamContent;
        }
    }

}

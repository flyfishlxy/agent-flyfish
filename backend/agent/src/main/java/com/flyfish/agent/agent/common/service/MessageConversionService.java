package com.flyfish.agent.agent.common.service;

import com.flyfish.agent.biz.dal.common.model.dto.PersistMessageItem;
import com.flyfish.agent.biz.dal.common.model.dto.PersistMessageRequest;
import com.flyfish.agent.infrastructure.util.JackSonUtils;
import io.agentscope.core.message.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * AgentScope Msg → biz DTO 转换服务
 * <p>
 * 负责将 AgentScope 框架的 Msg 对象转换为纯数据 DTO（PersistMessageRequest），
 * 供 biz 层的 ChatPersistenceService 使用。
 * <p>
 * 此服务位于 agent 层，因为它是 AI 框架与数据层之间的桥梁。
 */
@Slf4j
@Service
public class MessageConversionService {

    /**
     * 将 AgentScope Msg 列表转换为 biz 层的 PersistMessageRequest。
     *
     * @param threadId  会话线程ID
     * @param agentId   智能体编码
     * @param userId    用户ID
     * @param mergedMsgs AgentStreamContent.mergeMsg() 的输出
     * @return 纯数据 DTO，可直接传给 ChatPersistenceService.persistMessages()
     */
    public PersistMessageRequest convertToPersistRequest(String threadId, String agentId, String userId, List<Msg> mergedMsgs) {
        if (mergedMsgs == null || mergedMsgs.isEmpty()) {
            PersistMessageRequest empty = new PersistMessageRequest();
            empty.setThreadId(threadId);
            empty.setAgentId(agentId);
            empty.setUserId(userId);
            empty.setTitle(null);
            empty.setMessages(List.of());
            return empty;
        }

        // 提取第一条用户消息作为标题
        String title = null;
        for (Msg msg : mergedMsgs) {
            if (isUserRole(msg.getRole())) {
                title = extractTextContent(msg);
                if (title != null && title.length() > 64) {
                    title = title.substring(0, 64) + "...";
                }
                break;
            }
        }

        List<PersistMessageItem> items = convertToItemList(mergedMsgs);

        PersistMessageRequest request = new PersistMessageRequest();
        request.setThreadId(threadId);
        request.setAgentId(agentId);
        request.setUserId(userId);
        request.setTitle(title);
        request.setMessages(items);
        return request;
    }

    private List<PersistMessageItem> convertToItemList(List<Msg> mergedMsgs) {
        List<PersistMessageItem> result = new ArrayList<>();

        for (Msg msg : mergedMsgs) {
            String role = mapRole(msg.getRole());
            if (role == null) {
                continue;
            }

            // 分离思考内容与文本/工具内容
            String thinkingText = null;
            StringBuilder textBuilder = new StringBuilder();
            boolean hasToolBlocks = false;

            if (msg.getContent() != null) {
                for (ContentBlock block : msg.getContent()) {
                    if (block instanceof ThinkingBlock tb) {
                        thinkingText = tb.getThinking();
                    } else if (block instanceof TextBlock tb) {
                        if (textBuilder.length() > 0) textBuilder.append("\n");
                        textBuilder.append(tb.getText());
                    } else if (block instanceof ToolUseBlock || block instanceof ToolResultBlock) {
                        hasToolBlocks = true;
                    }
                }
            }

            String textContent = textBuilder.length() > 0 ? textBuilder.toString() : null;
            String metadataJson = extractMetadataJson(msg);

            // 跳过完全空内容的消息
            if ((thinkingText == null || thinkingText.isEmpty())
                    && (textContent == null || textContent.isEmpty())
                    && metadataJson == null) {
                continue;
            }

            // 思考内容单独存为一条 "think" 消息
            if (thinkingText != null && !thinkingText.isEmpty()) {
                PersistMessageItem thinkItem = new PersistMessageItem();
                thinkItem.setRole(role);
                thinkItem.setContent(thinkingText);
                thinkItem.setMessageType("think");
                thinkItem.setMetadataJson(null);
                thinkItem.setTokenUsage(null);
                thinkItem.setModelName(null);
                result.add(thinkItem);
            }

            // 非思考部分（文本或工具调用）
            if ((textContent != null && !textContent.isEmpty()) || metadataJson != null) {
                PersistMessageItem item = new PersistMessageItem();
                item.setRole(role);
                item.setContent(textContent != null ? textContent : "");
                item.setMessageType(hasToolBlocks ? "tool_call" : "text");
                item.setMetadataJson(metadataJson);
                item.setTokenUsage(extractTokenUsage(msg));
                item.setModelName(extractModelName(msg));
                result.add(item);
            }
        }
        return result;
    }

    /**
     * 判断是否为 user 角色
     */
    private boolean isUserRole(MsgRole role) {
        return role == MsgRole.USER;
    }

    /**
     * 映射 AgentScope MsgRole → 数据库 role 字段
     */
    private String mapRole(MsgRole role) {
        if (role == null) {
            return null;
        }
        return switch (role) {
            case USER -> "user";
            case ASSISTANT -> "assistant";
            case SYSTEM -> "system";
            case TOOL -> "tool";
        };
    }

    /**
     * 提取消息的纯文本内容
     */
    private String extractTextContent(Msg msg) {
        if (msg.getContent() == null || msg.getContent().isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (ContentBlock block : msg.getContent()) {
            if (block instanceof TextBlock textBlock) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(textBlock.getText());
            } else if (block instanceof ThinkingBlock thinkingBlock) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(thinkingBlock.getThinking());
            }
        }
        return sb.length() > 0 ? sb.toString() : null;
    }

    /**
     * 提取元数据 JSON（工具调用详情等）
     */
    private String extractMetadataJson(Msg msg) {
        if (msg.getContent() == null) {
            return null;
        }
        Map<String, Object> metadata = msg.getMetadata();
        if (metadata != null && !metadata.isEmpty()) {
            Map<String, Object> filtered = new java.util.LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : metadata.entrySet()) {
                String key = entry.getKey();
                if ("chat_usage".equals(key) || "model".equals(key) || "tool_result_detail".equals(key)) {
                    filtered.put(key, entry.getValue());
                }
            }
            if (!filtered.isEmpty()) {
                return JackSonUtils.toJson(filtered);
            }
        }

        // 提取工具调用信息
        List<Map<String, Object>> toolCalls = new ArrayList<>();
        for (ContentBlock block : msg.getContent()) {
            if (block instanceof ToolUseBlock toolUse) {
                Map<String, Object> tc = new java.util.LinkedHashMap<>();
                tc.put("toolCallId", toolUse.getId());
                tc.put("toolName", toolUse.getName());
                tc.put("input", toolUse.getInput());
                toolCalls.add(tc);
            } else if (block instanceof ToolResultBlock toolResult) {
                Map<String, Object> tr = new java.util.LinkedHashMap<>();
                tr.put("toolCallId", toolResult.getId());
                tr.put("toolName", toolResult.getName());
                toolCalls.add(tr);
            }
        }
        if (!toolCalls.isEmpty()) {
            return JackSonUtils.toJson(Map.of("toolCalls", toolCalls));
        }

        return null;
    }

    /**
     * 从 metadata 中提取 token 用量
     */
    private Integer extractTokenUsage(Msg msg) {
        if (msg.getMetadata() == null) {
            return null;
        }
        Object usage = msg.getMetadata().get("chat_usage");
        if (usage == null) {
            return null;
        }
        try {
            Map<String, Object> usageMap = JackSonUtils.fromJson(JackSonUtils.toJson(usage), new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});
            Object inputTokens = usageMap.get("inputTokens");
            Object outputTokens = usageMap.get("outputTokens");
            int input = inputTokens instanceof Number ? ((Number) inputTokens).intValue() : 0;
            int output = outputTokens instanceof Number ? ((Number) outputTokens).intValue() : 0;
            return input + output;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 从 metadata 中提取模型名称
     */
    private String extractModelName(Msg msg) {
        if (msg.getMetadata() == null) {
            return null;
        }
        Object model = msg.getMetadata().get("model");
        return model instanceof String ? (String) model : null;
    }
}

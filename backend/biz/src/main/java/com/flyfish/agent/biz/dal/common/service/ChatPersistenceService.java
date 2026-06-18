package com.flyfish.agent.biz.dal.common.service;

import com.flyfish.agent.biz.dal.common.mapper.ConversationMapper;
import com.flyfish.agent.biz.dal.common.mapper.MessageMapper;
import com.flyfish.agent.biz.dal.common.model.dto.ConversationDTO;
import com.flyfish.agent.biz.dal.common.model.dto.PersistMessageItem;
import com.flyfish.agent.biz.dal.common.model.dto.PersistMessageRequest;
import com.flyfish.agent.biz.dal.common.model.dto.WorkspaceDTO;
import com.flyfish.agent.biz.dal.common.model.po.ConversationPO;
import com.flyfish.agent.biz.dal.common.model.po.MessagePO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 对话消息持久化服务
 * <p>
 * 在对话流完成后，将合并后的消息列表异步写入 platform_conversation 和 platform_message 表。
 * 本服务只接收纯数据 DTO（PersistMessageRequest），不依赖任何 AI 框架。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatPersistenceService {

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;

    /**
     * 持久化一次对话的完整消息列表（接收纯数据 DTO）。
     * <p>
     * 如果该 threadId 已有 conversation 记录则追加消息，否则新建 conversation。
     *
     * @param request 纯数据持久化请求（由 agent 层 MessageConversionService 从 Msg 转换而来）
     */
    @Transactional
    public void persistMessages(PersistMessageRequest request) {
        if (request.getMessages() == null || request.getMessages().isEmpty()) {
            return;
        }

        try {
            ConversationPO conversation = conversationMapper.selectByThreadId(request.getThreadId());
            if (conversation == null) {
                conversation = createConversation(request);
            }

            List<MessagePO> messagePOList = convertToMessagePOList(request.getMessages(), conversation.getId());
            if (!messagePOList.isEmpty()) {
                messageMapper.batchInsert(messagePOList);
            }

            // 更新 conversation 的消息计数和最后消息时间
            conversation.setMessageCount(conversation.getMessageCount() + messagePOList.size());
            conversation.setLastMessageAt(LocalDateTime.now());
            conversation.setGmtModified(LocalDateTime.now());
            conversationMapper.updateById(conversation);

            log.info("Persisted {} messages for threadId={}, conversationId={}", messagePOList.size(), request.getThreadId(), conversation.getId());
        } catch (Exception e) {
            log.error("Failed to persist messages for threadId={}: {}", request.getThreadId(), e.getMessage(), e);
        }
    }

    private ConversationPO createConversation(PersistMessageRequest request) {
        LocalDateTime now = LocalDateTime.now();

        ConversationPO conversation = new ConversationPO();
        conversation.setId(generateUlid());
        conversation.setUserId(request.getUserId());
        conversation.setAgentCode(request.getAgentId());
        conversation.setTitle(request.getTitle());
        conversation.setThreadId(request.getThreadId());
        conversation.setStatus("active");
        conversation.setLastMessageAt(now);
        conversation.setMessageCount(0);
        conversation.setGmtCreated(now);
        conversation.setGmtModified(now);
        conversation.setGmtDeleted(LocalDateTime.of(9999, 12, 31, 23, 59, 59));
        conversation.setIsDeleted(0);

        conversationMapper.insert(conversation);
        return conversation;
    }

    private List<MessagePO> convertToMessagePOList(List<PersistMessageItem> items, Long conversationId) {
        LocalDateTime now = LocalDateTime.now();
        List<MessagePO> result = new ArrayList<>();

        int sortOrder = 0;
        for (PersistMessageItem item : items) {
            // 跳过完全空内容的消息
            if ((item.getContent() == null || item.getContent().isEmpty())
                    && (item.getMetadataJson() == null || item.getMetadataJson().isEmpty())) {
                continue;
            }

            result.add(buildMessagePO(conversationId, item.getRole(),
                    item.getContent() != null ? item.getContent() : "",
                    item.getMessageType() != null ? item.getMessageType() : "text",
                    item.getMetadataJson(), item.getTokenUsage(), item.getModelName(),
                    sortOrder++, now));
        }
        return result;
    }

    private MessagePO buildMessagePO(Long conversationId, String role, String content,
                                     String messageType, String metadataJson,
                                     Integer tokenUsage, String modelName,
                                     int sortOrder, LocalDateTime now) {
        MessagePO po = new MessagePO();
        po.setId(generateUlid());
        po.setConversationId(conversationId);
        po.setRole(role);
        po.setContent(content);
        po.setMessageType(messageType);
        po.setTokenUsage(tokenUsage);
        po.setModelName(modelName);
        po.setMetadataJson(metadataJson);
        po.setSortOrder(sortOrder);
        po.setGmtCreated(now);
        po.setGmtModified(now);
        po.setGmtDeleted(LocalDateTime.of(9999, 12, 31, 23, 59, 59));
        po.setIsDeleted(0);
        return po;
    }

    /**
     * 根据 threadId 逻辑删除会话及其消息
     */
    @Transactional
    public boolean deleteSession(String threadId) {
        ConversationPO conversation = conversationMapper.selectByThreadId(threadId);
        if (conversation == null) {
            return false;
        }
        messageMapper.deleteByConversationId(conversation.getId());
        conversationMapper.deleteByThreadId(threadId);
        log.info("Deleted session threadId={}, conversationId={}", threadId, conversation.getId());
        return true;
    }

    /**
     * 根据工作空间ID逻辑删除其下所有会话及消息
     */
    @Transactional
    public void deleteSessionsByWorkspaceId(Long workspaceId) {
        messageMapper.deleteByWorkspaceId(workspaceId);
        conversationMapper.deleteByWorkspaceId(workspaceId);
        log.info("Deleted sessions and messages under workspaceId={}", workspaceId);
    }

    /**
     * 将当前用户所有无归属（workspace_id IS NULL）的会话迁移到指定工作空间
     */
    public int migrateOrphanConversations(String userId, Long workspaceId) {
        return conversationMapper.updateWorkspaceIdByNull(userId, workspaceId);
    }

    /**
     * 根据关键词搜索用户会话（模糊匹配标题），返回 DTO
     */
    public List<ConversationDTO> searchConversations(String userId, String keyword) {
        List<ConversationPO> poList = conversationMapper.searchByKeyword(userId, keyword);
        return poList.stream().map(this::toConversationDTO).toList();
    }

    /**
     * 根据用户ID分页查询会话列表（按最后消息时间倒序）
     */
    public SessionPageResult listSessions(String userId, int pageNumber, int pageSize, Long workspaceId) {
        long totalCount;
        List<ConversationPO> conversations;
        if (workspaceId != null) {
            totalCount = conversationMapper.countByUserIdAndWorkspace(userId, workspaceId);
            int totalPages = (int) Math.ceil((double) totalCount / pageSize);
            long offset = (long) (pageNumber - 1) * pageSize;
            conversations = conversationMapper.selectByUserIdAndWorkspace(userId, workspaceId, offset, pageSize);

            return buildSessionPageResult(pageNumber, pageSize, totalPages, (int) totalCount, conversations);
        }

        totalCount = conversationMapper.countByUserId(userId);
        int totalPages = (int) Math.ceil((double) totalCount / pageSize);
        long offset = (long) (pageNumber - 1) * pageSize;
        conversations = conversationMapper.selectByUserId(userId, offset, pageSize);

        return buildSessionPageResult(pageNumber, pageSize, totalPages, (int) totalCount, conversations);
    }

    private SessionPageResult buildSessionPageResult(int pageNumber, int pageSize, int totalPages,
                                                     int totalCount, List<ConversationPO> conversations) {
        List<SessionItem> items = conversations.stream().map(c -> {
            SessionItem item = new SessionItem();
            item.setId(String.valueOf(c.getId()));
            item.setUserId(c.getUserId());
            item.setThreadId(c.getThreadId());
            item.setTitle(c.getTitle());
            item.setWorkspaceId(c.getWorkspaceId() != null ? String.valueOf(c.getWorkspaceId()) : null);
            item.setLastActiveTime(c.getLastMessageAt() != null ? c.getLastMessageAt().toString() : null);
            item.setGmtCreated(c.getGmtCreated().toString());
            return item;
        }).toList();

        SessionPageResult result = new SessionPageResult();
        result.setPageNumber(pageNumber);
        result.setPageSize(pageSize);
        result.setTotalPages(totalPages);
        result.setTotalCount(totalCount);
        result.setResults(items);
        return result;
    }

    /**
     * 根据 threadId 查询会话的聊天消息详情
     */
    public List<ChatMessageDetailItem> getChatDetail(String threadId) {
        ConversationPO conversation = conversationMapper.selectByThreadId(threadId);
        if (conversation == null) {
            return List.of();
        }

        List<MessagePO> messages = messageMapper.selectByConversationId(conversation.getId());
        List<ChatMessageDetailItem> items = new ArrayList<>();

        int index = 0;
        for (MessagePO msg : messages) {
            String frontendRole = reverseMapRole(msg.getRole());

            ChatMessageDetailItem item = new ChatMessageDetailItem();
            item.setId(String.valueOf(msg.getId()));
            item.setUserId(conversation.getUserId());
            item.setThreadId(threadId);
            item.setRunId(null);
            item.setAgent(conversation.getAgentCode());
            item.setMessageTime(msg.getGmtCreated().toString());
            item.setMessageIndex(index++);
            item.setRole(frontendRole.toLowerCase());

            BackendMsg backendMsg = new BackendMsg();
            backendMsg.setId(String.valueOf(msg.getId()));
            backendMsg.setName(null);
            backendMsg.setRole(frontendRole);
            backendMsg.setTimestamp(msg.getGmtCreated().toString());
            backendMsg.setMetadata(Map.of());

            List<MsgContentBlock> blocks = new ArrayList<>();

            if ("think".equals(msg.getMessageType())) {
                MsgContentBlock thinkingBlock = new MsgContentBlock();
                thinkingBlock.setType("thinking");
                thinkingBlock.setThinking(msg.getContent());
                blocks.add(thinkingBlock);
            } else {
                MsgContentBlock textBlock = new MsgContentBlock();
                textBlock.setType("text");
                textBlock.setText(msg.getContent());
                blocks.add(textBlock);
            }

            if (msg.getMetadataJson() != null && !msg.getMetadataJson().isEmpty()) {
                try {
                    Map<String, Object> meta = com.flyfish.agent.infrastructure.util.JackSonUtils.fromJson(msg.getMetadataJson(),
                            new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});
                    Object toolCallsObj = meta.get("toolCalls");
                    if (toolCallsObj instanceof List<?> toolCallsList) {
                        for (Object tcObj : toolCallsList) {
                            if (tcObj instanceof Map<?, ?> tc) {
                                MsgContentBlock toolBlock = new MsgContentBlock();
                                if ("tool_call".equals(msg.getMessageType())) {
                                    toolBlock.setType("tool_use");
                                    toolBlock.setId((String) tc.get("toolCallId"));
                                    toolBlock.setName((String) tc.get("toolName"));
                                    toolBlock.setInput((Map<String, Object>) tc.get("input"));
                                } else {
                                    toolBlock.setType("tool_result");
                                    toolBlock.setId((String) tc.get("toolCallId"));
                                    toolBlock.setName((String) tc.get("toolName"));
                                }
                                blocks.add(toolBlock);
                            }
                        }
                    }

                    Object toolResultDetail = meta.get("tool_result_detail");
                    if (toolResultDetail != null) {
                        backendMsg.setMetadata(Map.of("toolResultDetail", toolResultDetail));
                    }
                } catch (Exception e) {
                    log.debug("Failed to parse metadataJson for message {}: {}", msg.getId(), e.getMessage());
                }
            }

            backendMsg.setContent(blocks);
            item.setMessages(backendMsg);
            items.add(item);
        }

        return items;
    }

    /**
     * 反向映射数据库 role → 前端期望的大写 role
     */
    private String reverseMapRole(String dbRole) {
        if (dbRole == null) return "USER";
        return switch (dbRole.toLowerCase()) {
            case "assistant", "bot" -> "ASSISTANT";
            case "tool" -> "TOOL";
            case "system" -> "SYSTEM";
            default -> "USER";
        };
    }

    /**
     * ConversationPO → ConversationDTO
     */
    private ConversationDTO toConversationDTO(ConversationPO po) {
        ConversationDTO dto = new ConversationDTO();
        dto.setId(po.getId());
        dto.setUserId(po.getUserId());
        dto.setAgentCode(po.getAgentCode());
        dto.setTitle(po.getTitle());
        dto.setThreadId(po.getThreadId());
        dto.setStatus(po.getStatus());
        dto.setLastMessageAt(po.getLastMessageAt());
        dto.setWorkspaceId(po.getWorkspaceId());
        dto.setMessageCount(po.getMessageCount());
        dto.setGmtCreated(po.getGmtCreated());
        dto.setGmtModified(po.getGmtModified());
        return dto;
    }

    /**
     * 生成基于时间戳的业务主键（19位数字）
     */
    private Long generateUlid() {
        long timestamp = System.currentTimeMillis();
        long random = (long) (Math.random() * 10000);
        return timestamp * 10000 + random;
    }

    // ─── 内部 VO 类 ─────────────────────────────────────────────────────────

    @lombok.Data
    public static class SessionPageResult {
        private int pageNumber;
        private int pageSize;
        private int totalPages;
        private int totalCount;
        private List<SessionItem> results;
    }

    @lombok.Data
    public static class SessionItem {
        private String id;
        private String userId;
        private String threadId;
        private String title;
        private String workspaceId;
        private String lastActiveTime;
        private String gmtCreated;
    }

    @lombok.Data
    public static class ChatMessageDetailItem {
        private String id;
        private String userId;
        private String threadId;
        private String runId;
        private BackendMsg messages;
        private String agent;
        private String messageTime;
        private int messageIndex;
        private String role;
    }

    @lombok.Data
    public static class BackendMsg {
        private String id;
        private String name;
        private String role;
        private List<MsgContentBlock> content;
        private Map<String, Object> metadata;
        private String timestamp;
    }

    @lombok.Data
    public static class MsgContentBlock {
        private String type;
        private String text;
        private String thinking;
        private String id;
        private String name;
        private Map<String, Object> input;
        private Object content;
        private Object output;
        private Object metadata;
    }
}

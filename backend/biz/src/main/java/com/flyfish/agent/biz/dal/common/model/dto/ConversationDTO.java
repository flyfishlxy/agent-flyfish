package com.flyfish.agent.biz.dal.common.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 会话 DTO
 * <p>
 * Controller 返回此对象而非 ConversationPO，避免暴露数据库内部字段。
 */
@Data
public class ConversationDTO {

    private Long id;

    private String userId;

    private String agentCode;

    private String title;

    private String threadId;

    private String status;

    private LocalDateTime lastMessageAt;

    private Long workspaceId;

    private Integer messageCount;

    private LocalDateTime gmtCreated;

    private LocalDateTime gmtModified;
}

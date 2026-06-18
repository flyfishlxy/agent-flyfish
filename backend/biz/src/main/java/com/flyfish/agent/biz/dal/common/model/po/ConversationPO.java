package com.flyfish.agent.biz.dal.common.model.po;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 对话会话表(platform_conversation)实体类
 *
 * 
 * @since 2026-06-10
 */
@Data
public class ConversationPO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 物理主键 */
    private Long pkId;

    /** 业务主键（ULID） */
    private Long id;

    /** 所属用户ID */
    private String userId;

    /** 关联智能体编码 */
    private String agentCode;

    /** 会话标题 */
    private String title;

    /** SSE通道/线程ID */
    private String threadId;

    /** 会话状态: active/closed/archived */
    private String status;

    /** 最后一条消息时间 */
    private LocalDateTime lastMessageAt;

    /** 关联工作空间ID */
    private Long workspaceId;

    /** 消息数量 */
    private Integer messageCount;

    /** 创建时间 */
    private LocalDateTime gmtCreated;

    /** 更新时间 */
    private LocalDateTime gmtModified;

    /** 逻辑删除时间 */
    private LocalDateTime gmtDeleted;

    /** 1=已删除 0=未删除 */
    private Integer isDeleted;
}

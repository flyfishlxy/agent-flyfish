package com.flyfish.agent.biz.dal.common.model.dto;

import lombok.Data;

import java.util.List;

/**
 * 消息持久化请求 DTO
 * <p>
 * 由 agent 层组装，biz 层的 ChatPersistenceService.persistMessages() 接收此对象完成入库。
 */
@Data
public class PersistMessageRequest {

    /** 会话线程ID */
    private String threadId;

    /** 智能体编码 */
    private String agentId;

    /** 用户ID */
    private String userId;

    /** 会话标题（取第一条用户消息，由 agent 层提取） */
    private String title;

    /** 已转换好的消息列表 */
    private List<PersistMessageItem> messages;
}

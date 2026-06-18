package com.flyfish.agent.biz.dal.common.model.dto;

import lombok.Data;

/**
 * 消息持久化请求 DTO
 * <p>
 * 由 agent 层的 MessageConversionService 从 AgentScope Msg 转换而来，
 * biz 层的 ChatPersistenceService 只接收此纯数据对象，不依赖 agentscope 框架。
 */
@Data
public class PersistMessageItem {

    /** 角色: user/assistant/system/tool */
    private String role;

    /** 内容文本 */
    private String content;

    /** 消息类型: text/think/tool_call */
    private String messageType;

    /** 元数据 JSON（工具调用详情等） */
    private String metadataJson;

    /** Token 用量 */
    private Integer tokenUsage;

    /** 模型名称 */
    private String modelName;
}

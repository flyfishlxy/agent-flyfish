package com.flyfish.agent.biz.dal.common.model.po;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 消息表(platform_message)实体类
 *
 * 
 * @since 2026-06-10
 */
@Data
public class MessagePO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 物理主键 */
    private Long pkId;

    /** 业务主键（ULID） */
    private Long id;

    /** 所属会话ID */
    private Long conversationId;

    /** 角色: user/bot/system */
    private String role;

    /** 消息内容 */
    private String content;

    /** 消息类型: text/image/file/tool_call/think/output */
    private String messageType;

    /** Token消耗量 */
    private Integer tokenUsage;

    /** 关联文件ID列表(逗号分隔) */
    private String fileIds;

    /** 使用的模型名称 */
    private String modelName;

    /** 扩展元数据JSON */
    private String metadataJson;

    /** 排序序号 */
    private Integer sortOrder;

    /** 创建时间 */
    private LocalDateTime gmtCreated;

    /** 更新时间 */
    private LocalDateTime gmtModified;

    /** 逻辑删除时间 */
    private LocalDateTime gmtDeleted;

    /** 1=已删除 0=未删除 */
    private Integer isDeleted;
}

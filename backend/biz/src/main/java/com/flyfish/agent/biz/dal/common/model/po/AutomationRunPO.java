package com.flyfish.agent.biz.dal.common.model.po;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 自动化运行记录表(automation_run)实体类
 *
 * @since 2026-08-19
 */
@Data
public class AutomationRunPO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 物理主键 */
    private Long pkId;

    /** 业务主键（ULID 字符串） */
    private String id;

    /** 所属任务 */
    private String taskId;

    /** 所属用户 */
    private String userId;

    /** running / completed / failed */
    private String status;

    /** 完整智能体回复（拼接 Assistant TextBlock） */
    private String output;

    /** 执行摘要 */
    private String result;

    /** 失败时的错误信息 */
    private String error;

    /** manual / scheduled */
    private String triggerType;

    private String threadId;

    private String agentId;

    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    /** 执行耗时（毫秒） */
    private Long durationMs;

    private LocalDateTime gmtCreated;
}

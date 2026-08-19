package com.flyfish.agent.biz.dal.common.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 自动化运行记录传输对象
 *
 * @since 2026-08-19
 */
@Data
public class AutomationRunDTO {

    private String id;
    private String taskId;
    /** 所属用户 */
    private String userId;
    /** running / completed / failed */
    private String status;
    /** 完整智能体回复 */
    private String output;
    /** 执行摘要 */
    private String result;
    /** 失败错误信息 */
    private String error;
    /** manual / scheduled */
    private String triggerType;
    private String threadId;
    private String agentId;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    /** 耗时（毫秒） */
    private Long durationMs;
}

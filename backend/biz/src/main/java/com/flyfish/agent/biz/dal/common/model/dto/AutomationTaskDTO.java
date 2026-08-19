package com.flyfish.agent.biz.dal.common.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 自动化任务传输对象
 *
 * @since 2026-08-19
 */
@Data
public class AutomationTaskDTO {

    private String id;
    /** 所属用户（scheduled 触发时线程内无 UserContext，需随任务携带） */
    private String userId;
    private String name;
    private String description;
    /** standalone=独立自动化 / conversation=对话自动化 */
    private String type;
    /** cron 表达式 */
    private String schedule;
    /** 调度描述 */
    private String scheduleLabel;
    private String prompt;
    /** active / paused */
    private String status;
    private int totalRuns;
    private int successRuns;
    private int failedRuns;
    private LocalDateTime lastRunAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    /** 下次执行时间（运行时计算，不落库） */
    private LocalDateTime nextRunAt;
}

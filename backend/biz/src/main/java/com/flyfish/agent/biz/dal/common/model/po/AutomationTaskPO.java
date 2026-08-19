package com.flyfish.agent.biz.dal.common.model.po;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 自动化任务表(automation_task)实体类
 *
 * @since 2026-08-19
 */
@Data
public class AutomationTaskPO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 物理主键 */
    private Long pkId;

    /** 业务主键（ULID 字符串） */
    private String id;

    /** 所属用户 */
    private String userId;

    private String name;

    private String description;

    /** standalone=独立自动化 / conversation=对话自动化 */
    private String type;

    /** cron 表达式 */
    private String schedule;

    /** 调度描述（如 "每小时"、"每天 09:00"） */
    private String scheduleLabel;

    private String prompt;

    /** active / paused */
    private String status;

    private Integer totalRuns;

    private Integer successRuns;

    private Integer failedRuns;

    private LocalDateTime lastRunAt;

    private LocalDateTime gmtCreated;

    private LocalDateTime gmtModified;

    /** 逻辑删除 0=未删除 1=已删除 */
    private Integer isDeleted;
}

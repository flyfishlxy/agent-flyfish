package com.flyfish.agent.biz.dal.common.model.po;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Skill 调用统计表(skill_call_stats)实体类
 *
 * 
 * @since 2026-05-20
 */
@Data
public class SkillCallStatsPO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 物理主键 */
    private Long pkId;

    /** Skill 唯一标识 */
    private String skillId;

    /** 智能体名称 */
    private String agentName;

    /** 总调用次数 */
    private Long totalCalls;

    /** 成功调用次数 */
    private Long successCalls;

    /** 最近调用时间 */
    private LocalDateTime lastCalledAt;

    /** 创建时间 */
    private LocalDateTime gmtCreated;

    /** 更新时间 */
    private LocalDateTime gmtModified;
}

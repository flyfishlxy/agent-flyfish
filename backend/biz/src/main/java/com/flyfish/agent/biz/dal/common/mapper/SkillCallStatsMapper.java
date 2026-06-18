package com.flyfish.agent.biz.dal.common.mapper;

import com.flyfish.agent.biz.dal.common.model.po.SkillCallStatsPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * Skill 调用统计表(skill_call_stats)数据库访问层
 *
 * 
 * @since 2026-05-20
 */
@Mapper
public interface SkillCallStatsMapper {

    /**
     * 批量 upsert，按 skill_id 唯一键累加计数
     *
     * @param list 统计记录列表
     * @return 影响行数
     */
    int batchUpsert(@Param("list") List<SkillCallStatsPO> list);
}

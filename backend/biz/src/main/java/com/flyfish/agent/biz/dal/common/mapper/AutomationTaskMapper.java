package com.flyfish.agent.biz.dal.common.mapper;

import com.flyfish.agent.biz.dal.common.model.po.AutomationTaskPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 自动化任务表(automation_task)数据库访问层
 *
 * @since 2026-08-19
 */
@Mapper
public interface AutomationTaskMapper {

    int insert(AutomationTaskPO record);

    AutomationTaskPO selectById(@Param("id") String id);

    List<AutomationTaskPO> selectByUserId(@Param("userId") String userId);

    /** 查询所有未删除的任务（用于启动时恢复调度） */
    List<AutomationTaskPO> selectAllActive();

    int updateById(AutomationTaskPO record);

    /** 更新运行统计（total/success/failed/last_run_at），避免覆盖其他字段 */
    int updateRunStats(@Param("id") String id,
                       @Param("totalRuns") int totalRuns,
                       @Param("successRuns") int successRuns,
                       @Param("failedRuns") int failedRuns,
                       @Param("lastRunAt") java.time.LocalDateTime lastRunAt);

    /** 逻辑删除 */
    int deleteById(@Param("id") String id);
}

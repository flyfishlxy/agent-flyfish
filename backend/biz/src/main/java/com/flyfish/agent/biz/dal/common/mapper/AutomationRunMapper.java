package com.flyfish.agent.biz.dal.common.mapper;

import com.flyfish.agent.biz.dal.common.model.po.AutomationRunPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 自动化运行记录表(automation_run)数据库访问层
 *
 * @since 2026-08-19
 */
@Mapper
public interface AutomationRunMapper {

    int insert(AutomationRunPO record);

    AutomationRunPO selectById(@Param("id") String id);

    /** 分页查询某任务下的运行记录，可按状态筛选 */
    List<AutomationRunPO> selectByTaskId(@Param("taskId") String taskId,
                                         @Param("status") String status,
                                         @Param("offset") int offset,
                                         @Param("limit") int limit);

    long countByTaskId(@Param("taskId") String taskId, @Param("status") String status);

    int updateById(AutomationRunPO record);

    /** 物理删除（运行记录量大，逻辑删除无意义，直接删） */
    int deleteById(@Param("id") String id);

    /** 启动恢复时，把某任务下遗留的 running 状态置为 failed */
    int markTaskRunningFailed(@Param("taskId") String taskId,
                              @Param("completedAt") LocalDateTime completedAt);
}

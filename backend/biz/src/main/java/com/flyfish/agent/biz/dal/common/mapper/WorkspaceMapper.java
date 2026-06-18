package com.flyfish.agent.biz.dal.common.mapper;

import com.flyfish.agent.biz.dal.common.model.po.WorkspacePO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 工作空间表(platform_workspace)数据库访问层
 *
 * 
 * @since 2026-06-11
 */
@Mapper
public interface WorkspaceMapper {

    int insert(WorkspacePO record);

    WorkspacePO selectById(@Param("id") Long id);

    List<WorkspacePO> selectByUserId(@Param("userId") String userId);

    int updateById(WorkspacePO record);

    int deleteById(@Param("id") Long id);
}

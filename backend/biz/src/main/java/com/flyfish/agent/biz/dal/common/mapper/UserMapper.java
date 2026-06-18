package com.flyfish.agent.biz.dal.common.mapper;

import com.flyfish.agent.biz.dal.common.model.po.UserPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 用户表(platform_user)数据库访问层
 *
 * 
 * @since 2026-06-10
 */
@Mapper
public interface UserMapper {

    /**
     * 新增用户
     */
    int insert(UserPO record);

    /**
     * 根据 userId（登录账号）查询未删除的用户
     */
    UserPO selectByUserId(@Param("userId") String userId);

    /**
     * 更新最后登录时间
     */
    int updateLastLoginAt(@Param("id") Long id, @Param("lastLoginAt") String lastLoginAt);
}

package com.flyfish.agent.biz.dal.common.mapper;

import com.flyfish.agent.biz.dal.common.model.po.ConversationPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 对话会话表(platform_conversation)数据库访问层
 *
 * 
 * @since 2026-06-10
 */
@Mapper
public interface ConversationMapper {

    /**
     * 新增会话
     */
    int insert(ConversationPO record);

    /**
     * 根据 threadId 查询未删除的会话
     */
    ConversationPO selectByThreadId(@Param("threadId") String threadId);

    /**
     * 更新会话（消息数量、最后消息时间等）
     */
    int updateById(ConversationPO record);

    /**
     * 根据用户ID分页查询会话列表（按最后消息时间倒序）
     */
    List<ConversationPO> selectByUserId(@Param("userId") String userId,
                                        @Param("offset") long offset,
                                        @Param("limit") int limit);

    /**
     * 根据用户ID + 可选工作空间ID分页查询会话列表
     */
    List<ConversationPO> selectByUserIdAndWorkspace(@Param("userId") String userId,
                                                    @Param("workspaceId") Long workspaceId,
                                                    @Param("offset") long offset,
                                                    @Param("limit") int limit);

    /**
     * 根据用户ID查询会话总数
     */
    long countByUserId(@Param("userId") String userId);

    /**
     * 根据用户ID + 工作空间ID查询会话总数
     */
    long countByUserIdAndWorkspace(@Param("userId") String userId,
                                   @Param("workspaceId") Long workspaceId);

    /**
     * 根据关键词搜索用户会话（模糊匹配标题）
     */
    List<ConversationPO> searchByKeyword(@Param("userId") String userId, @Param("keyword") String keyword);

    /**
     * 批量将用户无归属（workspace_id IS NULL）的会话迁移到指定工作空间
     *
     * @return 受影响的行数
     */
    int updateWorkspaceIdByNull(@Param("userId") String userId, @Param("workspaceId") Long workspaceId);

    /**
     * 根据 threadId 逻辑删除会话（is_deleted=1）
     */
    int deleteByThreadId(@Param("threadId") String threadId);

    /**
     * 根据工作空间ID逻辑删除其下所有会话（is_deleted=1）
     */
    int deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);
}

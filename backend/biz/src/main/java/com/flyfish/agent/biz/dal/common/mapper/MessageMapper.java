package com.flyfish.agent.biz.dal.common.mapper;

import com.flyfish.agent.biz.dal.common.model.po.MessagePO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 消息表(platform_message)数据库访问层
 *
 * 
 * @since 2026-06-10
 */
@Mapper
public interface MessageMapper {

    /**
     * 批量插入消息
     */
    int batchInsert(@Param("list") List<MessagePO> list);

    /**
     * 根据会话ID查询消息列表（按 sort_order 排序）
     */
    List<MessagePO> selectByConversationId(@Param("conversationId") Long conversationId);

    /**
     * 根据会话ID逻辑删除消息（is_deleted=1）
     */
    int deleteByConversationId(@Param("conversationId") Long conversationId);

    /**
     * 根据工作空间ID逻辑删除其下所有会话的消息
     */
    int deleteByWorkspaceId(@Param("workspaceId") Long workspaceId);
}

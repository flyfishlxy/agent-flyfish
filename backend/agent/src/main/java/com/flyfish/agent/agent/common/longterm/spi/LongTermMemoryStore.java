package com.flyfish.agent.agent.common.longterm.spi;

import com.flyfish.agent.agent.common.longterm.core.MemoryGenerationResult;
import com.flyfish.agent.agent.common.longterm.model.MemoryScopeKey;

import java.util.Optional;

/**
 * 长期记忆存储抽象。
 *
 * <p>该接口定义稳定长期记忆的数据访问能力，支持查询、创建和基于版本号的更新。
 *
 * 
 * @since 2026-05-20
 */
public interface LongTermMemoryStore {

    /**
     * 按作用域查询长期记忆。
     *
     * @param scopeKey 记忆作用域
     * @return 长期记忆；不存在时返回空
     */
    Optional<LongTermMemoryView> findByScope(MemoryScopeKey scopeKey);

    /**
     * 创建一条新的长期记忆记录。
     *
     * @param scopeKey 记忆作用域
     * @param result 长期记忆正文及 usage 信息
     * @param maxDailyMemoryId 已汇总到的最大 daily memory 主键
     * @return 是否创建成功
     */
    boolean create(MemoryScopeKey scopeKey, MemoryGenerationResult result, long maxDailyMemoryId);

    /**
     * 使用乐观锁更新长期记忆正文和汇总游标。
     *
     * @param scopeKey 记忆作用域
     * @param expectedVersion 期望版本号
     * @param result 新的长期记忆正文及 usage 信息
     * @param maxDailyMemoryId 新的汇总游标
     * @return 是否更新成功
     */
    boolean updateConsolidated(
            MemoryScopeKey scopeKey,
            long expectedVersion,
            MemoryGenerationResult result,
            long maxDailyMemoryId);
}

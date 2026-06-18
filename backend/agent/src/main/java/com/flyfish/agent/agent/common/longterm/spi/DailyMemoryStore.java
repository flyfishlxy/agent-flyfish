package com.flyfish.agent.agent.common.longterm.spi;

import com.flyfish.agent.agent.common.longterm.core.MemoryGenerationResult;
import com.flyfish.agent.agent.common.longterm.model.MemoryRecordContext;
import com.flyfish.agent.agent.common.longterm.model.MemoryScopeKey;

import java.util.List;

/**
 * daily memory 存储抽象。
 *
 * <p>该接口定义近场记忆的数据访问能力，核心层只依赖该接口，不依赖具体数据库。
 *
 * 
 * @since 2026-05-20
 */
public interface DailyMemoryStore {

    /**
     * 保存一条 daily memory。
     *
     * @param context 写入上下文
     * @param result daily memory 内容及 usage 信息
     * @return 是否写入成功
     */
    boolean save(MemoryRecordContext context, MemoryGenerationResult result);

    /**
     * 查询最近的若干条 daily memory。
     *
     * @param scopeKey 记忆作用域
     * @param limit 返回条数上限
     * @return 最近的 daily memory 列表
     */
    List<DailyMemoryView> findRecent(MemoryScopeKey scopeKey, int limit);

    /**
     * 查询指定游标之后的增量 daily memory。
     *
     * @param scopeKey 记忆作用域
     * @param afterId 游标 ID，返回值要求严格大于该值
     * @param limit 返回条数上限
     * @return 增量 daily memory 列表
     */
    List<DailyMemoryView> findAfterId(MemoryScopeKey scopeKey, long afterId, int limit);
}

package com.flyfish.agent.agent.common.longterm.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * daily memory 写入上下文。
 *
 * 
 * @since 2026-05-20
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MemoryRecordContext {

    private String agentId;
    private String userId;
    private String sessionId;
    private String runId;
    /**
     * 检索到的最近一次的 daily memory,用户总结时候去重，防止重复生成内容
     */
    @Builder.Default
    private List<String> retrievedRecentDailyMemories = List.of();
    /**
     * 长期记忆内容
     */
    private String longTermMemory;
    /**
     * 将写入上下文转换为查询/汇总使用的作用域主键。
     *
     * @return 记忆作用域主键
     */
    public MemoryScopeKey toScopeKey() {
        return new MemoryScopeKey(agentId, userId);
    }
}

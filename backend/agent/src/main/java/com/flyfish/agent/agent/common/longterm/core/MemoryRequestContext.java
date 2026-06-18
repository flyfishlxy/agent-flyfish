package com.flyfish.agent.agent.common.longterm.core;

import com.flyfish.agent.agent.common.longterm.model.MemoryRecordContext;
import lombok.Builder;

/**
 * 单次请求的长期记忆线程上下文。
 *
 * @param agentId Agent 标识
 * @param userId 用户标识
 * @param sessionId 会话标识
 * @param runId 本次运行标识
 */
@Builder
public record MemoryRequestContext(
        String agentId,
        String userId,
        String sessionId,
        String runId) {

    public MemoryRecordContext toMemoryRecordContext() {
        return MemoryRecordContext.builder()
                .agentId(agentId)
                .userId(userId)
                .sessionId(sessionId)
                .runId(runId)
                .build();
    }
}

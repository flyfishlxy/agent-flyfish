package com.flyfish.agent.agent.common.longterm.model;

/**
 * 长期记忆作用域主键。
 *
 * @param agentId Agent 标识
 * @param userId 用户标识
 * 
 * @since 2026-05-20
 */
public record MemoryScopeKey(
        String agentId,
        String userId) {
}

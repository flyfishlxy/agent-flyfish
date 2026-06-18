package com.flyfish.agent.agent.common.longterm.spi;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 长期记忆读模型。
 *
 * <p>仅暴露核心业务字段，避免将持久化层字段直接透传到核心层。
 *
 * 
 * @since 2026-05-20
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LongTermMemoryView {

    /**
     * 长期记忆正文。
     */
    private String content;

    /**
     * 已汇总到的最大 daily memory 游标。
     */
    private Long maxDailyMemoryId;

    /**
     * 乐观锁版本号。
     */
    private Long version;

    /**
     * 最近修改时间。
     */
    private Instant modifiedAt;
}

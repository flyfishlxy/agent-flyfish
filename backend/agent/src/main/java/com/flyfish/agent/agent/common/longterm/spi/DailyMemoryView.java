package com.flyfish.agent.agent.common.longterm.spi;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * daily memory 读模型。
 *
 * <p>仅暴露核心业务字段，避免将持久化细节透传到 SPI 外部。
 *
 * 
 * @since 2026-05-20
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DailyMemoryView {

    /**
     * 递增游标，用于长期记忆汇总推进进度。
     */
    private Long sequenceId;

    /**
     * daily memory 正文。
     */
    private String content;
}

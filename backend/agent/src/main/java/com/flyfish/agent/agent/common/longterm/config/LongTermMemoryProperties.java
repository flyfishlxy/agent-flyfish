package com.flyfish.agent.agent.common.longterm.config;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Duration;

/**
 * 长期记忆模块配置。
 *
 * <p>该参数对象用于统一控制：
 * <ul>
 *     <li>daily memory 的长度与召回条数</li>
 *     <li>long-term memory 的最大长度</li>
 *     <li>异步汇总的批量大小、阈值与时间窗口</li>
 * </ul>
 *
 * 
 * @since 2026-05-20
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LongTermMemoryProperties {

    /**
     * 读取长期记忆时，附带召回的最近 daily memory 条数。
     */
    @Builder.Default
    private int recentDailyMemoryLimit = 10;

    /**
     * 单条 daily memory 的最大长度。
     */
    @Builder.Default
    private int maxDailyMemoryLength = 200;

    /**
     * 长期记忆正文的最大长度。
     */
    @Builder.Default
    private int maxLongTermMemoryLength = 1300;

    /**
     * 单次异步汇总时最多处理的 daily memory 数量。
     */
    @Builder.Default
    private int consolidationBatchSize = 100;

    /**
     * 待汇总 daily memory 达到该阈值后触发长期汇总。
     */
    @Builder.Default
    private int consolidationThreshold = 20;

    /**
     * 即使待汇总数量不足阈值，超过该时间窗口也允许触发一次汇总。
     */
    @Builder.Default
    private Duration consolidationMaxInterval = Duration.ofMinutes(120);

    /**
     * daily memory 抽取阶段表示“无需记忆”的固定标记。
     */
    @Builder.Default
    private String noMemoryMarker = "NO_REPLY";



}

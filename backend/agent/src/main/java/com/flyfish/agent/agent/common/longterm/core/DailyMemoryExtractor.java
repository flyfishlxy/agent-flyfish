package com.flyfish.agent.agent.common.longterm.core;

import com.flyfish.agent.agent.common.longterm.model.MemoryRecordContext;
import io.agentscope.core.message.Msg;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * daily memory 抽取器。
 *
 * <p>负责将一轮请求中的消息窗口提炼为一句简短记忆，或者返回约定的"无需记忆"标记。
 *
 * 
 * @since 2026-05-20
 */
public interface DailyMemoryExtractor {

    /**
     * 从本轮消息中抽取一条 daily memory。
     *
     * @param context 记忆写入上下文
     * @param msgs 本轮消息窗口
     * @return 抽取结果；包含文本以及本次模型调用的 usage 信息
     */
    Mono<MemoryGenerationResult> extract(MemoryRecordContext context, List<Msg> msgs);
}

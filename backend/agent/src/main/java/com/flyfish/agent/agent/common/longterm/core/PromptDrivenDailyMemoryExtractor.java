package com.flyfish.agent.agent.common.longterm.core;

import com.flyfish.agent.agent.common.longterm.config.LongTermMemoryProperties;
import com.flyfish.agent.agent.common.longterm.model.MemoryRecordContext;
import io.agentscope.core.message.Msg;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * 基于 prompt 的 daily memory 抽取器。
 *
 * <p>该实现先通过 {@link MemoryPromptProvider} 生成抽取提示词，再通过
 * {@link MemoryTextGenerator} 调用模型得到结果。
 *
 * 
 * @since 2026-05-20
 */
@Slf4j
public class PromptDrivenDailyMemoryExtractor implements DailyMemoryExtractor {

    /**
     * 提示词提供器。
     */
    private final MemoryPromptProvider promptProvider;
    /**
     * 文本生成器。
     */
    private final MemoryTextGenerator textGenerator;
    /**
     * 长期记忆配置。
     */
    private final LongTermMemoryProperties properties;

    /**
     * 构造抽取器。
     *
     * @param promptProvider 提示词提供器
     * @param textGenerator 文本生成器
     * @param properties 长期记忆配置
     */
    public PromptDrivenDailyMemoryExtractor(
            MemoryPromptProvider promptProvider,
            MemoryTextGenerator textGenerator,
            LongTermMemoryProperties properties) {
        this.promptProvider = promptProvider;
        this.textGenerator = textGenerator;
        this.properties = properties;
    }

    /**
     * 抽取 daily memory。
     *
     * @param context 写入上下文
     * @param msgs 本轮消息窗口
     * @return daily memory 抽取结果
     */
    @Override
    public Mono<MemoryGenerationResult> extract(MemoryRecordContext context, List<Msg> msgs) {
        String prompt = promptProvider.buildDailyExtractionPrompt(
                context,
                msgs,
                properties.getMaxDailyMemoryLength(),
                properties.getNoMemoryMarker());
        log.info("daily memory 抽取prompt结果:{}", prompt);
        return textGenerator.generate(prompt).doOnNext(result -> log.info("daily memory 抽取结果:{}", result));
    }
}

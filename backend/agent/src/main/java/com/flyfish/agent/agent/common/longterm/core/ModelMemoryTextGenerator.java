package com.flyfish.agent.agent.common.longterm.core;

import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.core.model.Model;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 基于 AgentScope {@link Model} 的记忆文本生成器。
 *
 * <p>该实现将 prompt 包装为用户消息，调用模型生成文本，并汇总流式结果中的文本、
 * token 用量和耗时。
 *
 * 
 * @since 2026-05-20
 */
public class ModelMemoryTextGenerator implements MemoryTextGenerator {

    /**
     * 底层模型实例。
     */
    private final Model model;

    /**
     * 构造生成器。
     *
     * @param model AgentScope 模型实例
     */
    public ModelMemoryTextGenerator(Model model) {
        this.model = model;
    }

    /**
     * 调用模型生成文本。
     *
     * @param prompt 提示词
     * @return 生成结果；空 prompt 时直接返回空结果
     */
    @Override
    public Mono<MemoryGenerationResult> generate(String prompt) {
        if (prompt == null || prompt.isBlank()) {
            return Mono.just(MemoryGenerationResult.ofText(""));
        }
        Msg request = Msg.builder()
                .role(MsgRole.USER)
                .content(TextBlock.builder().text(prompt).build())
                .build();

        return model.stream(List.of(request), null, null)
                .collectList()
                .map(this::buildResult);
    }

    /**
     * 将流式模型结果中的文本块拼接成最终输出。
     *
     * @param chunks 模型响应分片
     * @return 拼接后的文本及模型统计信息
     */
    private MemoryGenerationResult buildResult(List<ChatResponse> chunks) {
        String text = chunks.stream()
                .filter(Objects::nonNull)
                .flatMap(chunk -> chunk.getContent().stream())
                .filter(TextBlock.class::isInstance)
                .map(TextBlock.class::cast)
                .map(TextBlock::getText)
                .collect(Collectors.joining())
                .trim();
        ChatUsage usage = chunks.stream()
                .filter(Objects::nonNull)
                .map(ChatResponse::getUsage)
                .filter(Objects::nonNull)
                .reduce((ignored, current) -> current)
                .orElse(null);
        if (usage == null) {
            return MemoryGenerationResult.ofText(text);
        }
        return new MemoryGenerationResult(
                text,
                usage.getInputTokens(),
                usage.getOutputTokens(),
                usage.getTotalTokens(),
                usage.getTime());
    }
}

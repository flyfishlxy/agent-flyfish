package com.flyfish.agent.agent.common.longterm.core;

import reactor.core.publisher.Mono;

/**
 * 记忆文本生成器。
 *
 * <p>负责将 prompt 交给底层模型或远程服务，并返回最终生成文本及统计信息。
 *
 * 
 * @since 2026-05-20
 */
public interface MemoryTextGenerator {

    /**
     * 根据提示词生成文本。
     *
     * @param prompt 提示词
     * @return 模型返回的文本、token 用量与耗时
     */
    Mono<MemoryGenerationResult> generate(String prompt);
}

package com.flyfish.agent.agent.common.longterm.core;

/**
 * 记忆文本生成结果。
 *
 * <p>除模型生成的文本外，同时携带本次请求的 token 用量与耗时信息。
 *
 * @param text 生成文本
 * @param inputTokens 输入 token 数
 * @param outputTokens 输出 token 数
 * @param totalTokens 总 token 数
 * @param elapsedSeconds 耗时，单位秒
 * 
 * @since 2026-05-20
 */
public record MemoryGenerationResult(
        String text,
        int inputTokens,
        int outputTokens,
        int totalTokens,
        double elapsedSeconds) {

    /**
     * 构造仅包含文本的默认结果。
     *
     * @param text 生成文本
     * @return 默认 token 与耗时均为 0 的结果
     */
    public static MemoryGenerationResult ofText(String text) {
        String safeText = text == null ? "" : text;
        return new MemoryGenerationResult(safeText, 0, 0, 0, 0D);
    }
}

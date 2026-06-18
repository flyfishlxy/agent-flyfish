package com.flyfish.agent.agent.common.longterm.core;

import com.flyfish.agent.agent.common.longterm.model.MemoryRecordContext;
import com.flyfish.agent.agent.common.longterm.model.MemoryScopeKey;
import io.agentscope.core.message.Msg;

import java.util.List;

/**
 * 记忆提示词提供器。
 *
 * <p>负责将业务上下文、消息内容和模块约束组装为模型可执行的提示词。
 *
 * 
 * @since 2026-05-20
 */
public interface MemoryPromptProvider {

    /**
     * 构建 daily memory 抽取提示词。
     *
     * @param context 写入上下文
     * @param msgs 本轮消息窗口
     * @param maxLength 最大输出长度
     * @param noMemoryMarker 无需记忆标记
     * @return 抽取提示词
     */
    String buildDailyExtractionPrompt(MemoryRecordContext context, List<Msg> msgs, int maxLength, String noMemoryMarker);

    /**
     * 构建长期记忆汇总提示词。
     *
     * @param scopeKey 记忆作用域
     * @param existingContent 当前长期记忆正文
     * @param increments 新增 daily memory 列表
     * @param maxLength 最大输出长度
     * @return 汇总提示词
     */
    String buildConsolidationPrompt(MemoryScopeKey scopeKey, String existingContent, List<String> increments, int maxLength);
}

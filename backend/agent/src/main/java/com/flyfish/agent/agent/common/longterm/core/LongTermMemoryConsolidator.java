package com.flyfish.agent.agent.common.longterm.core;

import com.flyfish.agent.agent.common.longterm.config.LongTermMemoryProperties;
import com.flyfish.agent.agent.common.longterm.model.MemoryScopeKey;
import com.flyfish.agent.agent.common.longterm.spi.DailyMemoryStore;
import com.flyfish.agent.agent.common.longterm.spi.DailyMemoryView;
import com.flyfish.agent.agent.common.longterm.spi.LongTermMemoryStore;
import com.flyfish.agent.agent.common.longterm.spi.LongTermMemoryView;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.time.Instant;
import java.util.List;

/**
 * 长期记忆异步汇总器。
 *
 * <p>负责将增量 daily memory 合并到长期记忆正文中，并推进 {@code maxDailyMemoryId} 游标。
 */
@Slf4j
public class LongTermMemoryConsolidator {

    /**
     * daily memory 存储抽象。
     */
    private final DailyMemoryStore dailyMemoryStore;
    /**
     * 长期记忆存储抽象。
     */
    private final LongTermMemoryStore longTermMemoryStore;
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
     * 异步调度器。
     */
    private final Scheduler scheduler;

    /**
     * 构造汇总器，使用默认的 {@link Schedulers#boundedElastic()} 调度器。
     *
     * @param dailyMemoryStore daily memory 存储抽象
     * @param longTermMemoryStore 长期记忆存储抽象
     * @param promptProvider 提示词提供器
     * @param textGenerator 文本生成器
     * @param properties 长期记忆配置
     */
    public LongTermMemoryConsolidator(
            DailyMemoryStore dailyMemoryStore,
            LongTermMemoryStore longTermMemoryStore,
            MemoryPromptProvider promptProvider,
            MemoryTextGenerator textGenerator,
            LongTermMemoryProperties properties) {
        this(dailyMemoryStore, longTermMemoryStore, promptProvider, textGenerator, properties, Schedulers.boundedElastic());
    }

    /**
     * 构造汇总器。
     *
     * @param dailyMemoryStore daily memory 存储抽象
     * @param longTermMemoryStore 长期记忆存储抽象
     * @param promptProvider 提示词提供器
     * @param textGenerator 文本生成器
     * @param properties 长期记忆配置
     * @param scheduler 异步调度器
     */
    public LongTermMemoryConsolidator(
            DailyMemoryStore dailyMemoryStore,
            LongTermMemoryStore longTermMemoryStore,
            MemoryPromptProvider promptProvider,
            MemoryTextGenerator textGenerator,
            LongTermMemoryProperties properties,
            Scheduler scheduler) {
        this.dailyMemoryStore = dailyMemoryStore;
        this.longTermMemoryStore = longTermMemoryStore;
        this.promptProvider = promptProvider;
        this.textGenerator = textGenerator;
        this.properties = properties;
        this.scheduler = scheduler;
    }

    /**
     * 异步触发长期记忆汇总。
     *
     * <p>若当前不满足阈值或时间窗口条件，则本次不执行实际汇总。
     *
     * @param scopeKey 记忆作用域
     */
    public void triggerAsync(MemoryScopeKey scopeKey) {
        Mono.defer(() -> Mono.fromCallable(() -> loadConsolidationContext(scopeKey))
                .flatMap(context -> shouldConsolidate(context) ? consolidate(scopeKey, context) : Mono.empty()))
                .subscribeOn(scheduler)
                .onErrorResume(error -> Mono.empty())
                .subscribe();
    }



    /**
     * 判断当前是否应该触发汇总。
     *
     * @return 是否应当汇总
     */
    private boolean shouldConsolidate(ConsolidationContext context) {
        List<DailyMemoryView> pending = context.pendingDailyMemories();
        if (pending.isEmpty()) {
            return false;
        }
        if (pending.size() >= properties.getConsolidationThreshold()) {
            return true;
        }
        Instant updatedAt = context.currentState().getModifiedAt();
        if (updatedAt == null) {
            return true;
        }
        return updatedAt.plus(properties.getConsolidationMaxInterval()).isBefore(Instant.now());
    }

    private Mono<Void> consolidate(MemoryScopeKey scopeKey, ConsolidationContext context) {
        List<DailyMemoryView> increments = trimToBatchSize(context.pendingDailyMemories());
        if (increments.isEmpty()) {
            return Mono.empty();
        }
        LongTermMemoryView current = context.currentState();
        List<String> contents = increments.stream().map(DailyMemoryView::getContent).toList();
        String prompt = promptProvider.buildConsolidationPrompt(
                scopeKey,
                blankToEmpty(current.getContent()),
                contents,
                properties.getMaxLongTermMemoryLength());
        log.info("长期记忆合并prompt结果:{}", prompt);
        long maxDailyMemoryId = increments.get(increments.size() - 1).getSequenceId();
        return textGenerator.generate(prompt)
                .filter(result -> !result.text().isBlank())
                .doOnNext(result -> { log.info("长期记忆合并结果:{}", result);})
                .flatMap(result -> Mono.fromRunnable(() -> persist(scopeKey, current, result, maxDailyMemoryId)));
    }

    private ConsolidationContext loadConsolidationContext(MemoryScopeKey scopeKey) {
        LongTermMemoryView current = longTermMemoryStore.findByScope(scopeKey).orElseGet(this::emptyState);
        List<DailyMemoryView> pending = dailyMemoryStore.findAfterId(
                scopeKey,
                defaultLong(current.getMaxDailyMemoryId()),
                Math.max(properties.getConsolidationBatchSize(), Math.max(properties.getConsolidationThreshold(), 1)));
        return new ConsolidationContext(current, pending == null ? List.of() : pending);
    }

    private List<DailyMemoryView> trimToBatchSize(List<DailyMemoryView> pending) {
        if (pending.size() <= properties.getConsolidationBatchSize()) {
            return pending;
        }
        return pending.subList(0, properties.getConsolidationBatchSize());
    }

    /**
     * 持久化汇总结果。
     *
     * @param scopeKey 记忆作用域
     * @param current 当前长期记忆状态
     * @param result 新的长期记忆结果
     * @param maxDailyMemoryId 新游标
     */
    private void persist(
            MemoryScopeKey scopeKey,
            LongTermMemoryView current,
            MemoryGenerationResult result,
            long maxDailyMemoryId) {
        if (defaultLong(current.getVersion()) == 0L && defaultLong(current.getMaxDailyMemoryId()) == 0L) {
            longTermMemoryStore.create(scopeKey, result, maxDailyMemoryId);
            return;
        }
        longTermMemoryStore.updateConsolidated(
                scopeKey,
                defaultLong(current.getVersion()),
                result,
                maxDailyMemoryId);
    }



    /**
     * 构造一个“空状态”的长期记忆实体。
     *
     * @return 默认空状态
     */
    private LongTermMemoryView emptyState() {
        return LongTermMemoryView.builder()
                .content("")
                .maxDailyMemoryId(0L)
                .version(0L)
                .build();
    }

    /**
     * 将可空长整型安全转换为基础类型。
     *
     * @param value 输入值
     * @return 非空 long 值
     */
    private static long defaultLong(Long value) {
        return value == null ? 0L : value;
    }

    /**
     * 将空字符串安全转换为空串。
     *
     * @param value 输入字符串
     * @return 非空字符串
     */
    private static String blankToEmpty(String value) {
        return value == null ? "" : value;
    }

    private record ConsolidationContext(
            LongTermMemoryView currentState,
            List<DailyMemoryView> pendingDailyMemories) {
    }
}

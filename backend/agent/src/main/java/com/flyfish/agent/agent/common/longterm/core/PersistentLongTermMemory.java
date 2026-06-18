package com.flyfish.agent.agent.common.longterm.core;

import com.flyfish.agent.agent.common.longterm.config.LongTermMemoryProperties;
import com.flyfish.agent.agent.common.longterm.model.MemoryRecordContext;
import com.flyfish.agent.agent.common.longterm.model.MemoryScopeKey;
import com.flyfish.agent.agent.common.longterm.spi.DailyMemoryStore;
import com.flyfish.agent.agent.common.longterm.spi.DailyMemoryView;
import com.flyfish.agent.agent.common.longterm.spi.LongTermMemoryStore;
import com.flyfish.agent.agent.common.longterm.spi.LongTermMemoryView;
import io.agentscope.core.memory.LongTermMemory;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.model.Model;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 持久化长期记忆核心实现。
 *
 * <p>该类实现 AgentScope 的 {@link LongTermMemory} 接口，对外暴露：
 * <ul>
 *     <li>{@link #retrieve(Msg)}：读取长期记忆和最近 daily memory</li>
 *     <li>{@link #record(List)}：写入 daily memory 并异步触发汇总</li>
 * </ul>
 *
 * 
 * @since 2026-05-20
 */
@Slf4j
public class PersistentLongTermMemory implements LongTermMemory {

    /**
     * daily memory 存储抽象。
     */
    private final DailyMemoryStore dailyMemoryStore;
    /**
     * 长期记忆存储抽象。
     */
    private final LongTermMemoryStore longTermMemoryStore;
    /**
     * daily memory 抽取器。
     */
    private final DailyMemoryExtractor dailyMemoryExtractor;
    /**
     * 长期记忆汇总器。
     */
    private final LongTermMemoryConsolidator consolidator;
    /**
     * 长期记忆上下文。
     */
    private final MemoryRecordContext memoryRecordContext;
    /**
     * 长期记忆配置。
     */
    private final LongTermMemoryProperties properties;
    /**
     * 长期记忆动态开关。
     */
    private final MemorySwitchService memorySwitchService;


    /**
     * 创建 builder，要求调用方只提供最核心的全局依赖。
     *
     * @param dailyMemoryStore    daily memory 存储
     * @param longTermMemoryStore 长期记忆存储
     * @param model               全局模型依赖
     * @return builder 实例
     */
    public static Builder builder(
            DailyMemoryStore dailyMemoryStore,
            LongTermMemoryStore longTermMemoryStore,
            Model model) {
        return new Builder(dailyMemoryStore, longTermMemoryStore, model);
    }

    /**
     * 构造长期记忆实现。
     *
     * @param dailyMemoryStore     daily memory 存储抽象
     * @param longTermMemoryStore  长期记忆存储抽象
     * @param dailyMemoryExtractor daily memory 抽取器
     * @param consolidator         长期记忆汇总器
     * @param memoryRecordContext  长期记忆上下文
     * @param properties           长期记忆配置
     */
    private PersistentLongTermMemory(
            DailyMemoryStore dailyMemoryStore,
            LongTermMemoryStore longTermMemoryStore,
            DailyMemoryExtractor dailyMemoryExtractor,
            LongTermMemoryConsolidator consolidator,
            MemoryRecordContext memoryRecordContext,
            LongTermMemoryProperties properties,
            MemorySwitchService memorySwitchService) {
        this.dailyMemoryStore = dailyMemoryStore;
        this.longTermMemoryStore = longTermMemoryStore;
        this.dailyMemoryExtractor = dailyMemoryExtractor;
        this.consolidator = consolidator;
        this.memoryRecordContext = memoryRecordContext;
        this.properties = properties;
        this.memorySwitchService = memorySwitchService;
    }

    /**
     * 记录一轮消息窗口的长期记忆。
     *
     * <p>执行顺序：
     * <ol>
     *     <li>获取写入上下文</li>
     *     <li>抽取 daily memory</li>
     *     <li>写入 daily memory</li>
     *     <li>异步触发长期汇总</li>
     * </ol>
     *
     * @param msgs 当前消息窗口
     * @return 记录完成信号
     */
    @Override
    public Mono<Void> record(List<Msg> msgs) {
        if (msgs == null || msgs.isEmpty()) {
            return Mono.empty();
        }
        if (!memorySwitchService.isRecordEnabled()) {
            log.info("Skip long term memory record because record switch is disabled, agentId={}, userId={}",
                    memoryRecordContext.getAgentId(), memoryRecordContext.getUserId());
            return Mono.empty();
        }
        //记录的时候需要过滤掉消息中的的特殊消息,减少token消耗和上下文污染，比如：工具，记忆拼接
        //框架是将长期记忆拼接后作为一个user消息放进去的，这个消息对于总结没有意义，可过滤, 且框架中给这个消息设置了一个固定的名字：long_term_memory
        List<Msg> msgList = msgs.stream()
                .filter(f -> !Objects.equals(f.getRole(), MsgRole.TOOL))
                .filter(f -> !Objects.equals(f.getName(), "long_term_memory"))
                .toList();

        return dailyMemoryExtractor.extract(memoryRecordContext, msgList)
                .filter(result -> !result.text().isBlank())
                .filter(result -> !properties.getNoMemoryMarker().equalsIgnoreCase(result.text()))
                .flatMap(result -> Mono.fromCallable(() -> saveDailyMemory(memoryRecordContext, result)))
                .doOnNext(saved -> {
                    if (saved) {
                        consolidator.triggerAsync(memoryRecordContext.toScopeKey());
                    }
                })
                .then()
                .onErrorResume(error -> {
                    log.error("Failed to record long term memory", error);
                    return Mono.empty();
                });

    }

    /**
     * 读取长期记忆和最近的 daily memory。
     *
     * @param msg 当前输入消息
     * @return 供 Agent 注入上下文的记忆文本
     */
    @Override
    public Mono<String> retrieve(Msg msg) {
        if (!memorySwitchService.isRetrieveEnabled()) {
            log.info("Skip long term memory retrieve because retrieve switch is disabled, agentId={}, userId={}",
                    memoryRecordContext.getAgentId(), memoryRecordContext.getUserId());
            memoryRecordContext.setRetrievedRecentDailyMemories(List.of());
            memoryRecordContext.setLongTermMemory(null);
            return Mono.just("");
        }
        return Mono.fromCallable(() -> buildMemorySnapshot(memoryRecordContext.toScopeKey()))
                .map(snapshot -> {
                    memoryRecordContext.setRetrievedRecentDailyMemories(snapshot.recentDailyMemories());
                    memoryRecordContext.setLongTermMemory(snapshot.longTermMemory());
                    return snapshot.renderedMemory();
                })
                .onErrorReturn("");
    }

    /**
     * 持久化一条 daily memory。
     *
     * @param context 写入上下文
     * @param result  daily memory 结果
     * @return 是否写入成功
     */
    private boolean saveDailyMemory(MemoryRecordContext context, MemoryGenerationResult result) {
        return dailyMemoryStore.save(context, result);
    }

    /**
     * 组装最终返回给 Agent 的记忆文本。
     *
     * @param scopeKey 记忆作用域
     * @return 格式化后的记忆文本
     */
    private MemorySnapshot buildMemorySnapshot(MemoryScopeKey scopeKey) {
        Optional<LongTermMemoryView> longTermMemory = longTermMemoryStore.findByScope(scopeKey);
        Long lastDailyMemoryId = longTermMemory.map(LongTermMemoryView::getMaxDailyMemoryId).orElse(null);

        List<DailyMemoryView> recentDaily = dailyMemoryStore.findRecent(scopeKey, properties.getRecentDailyMemoryLimit());
        List<DailyMemoryView> orderedRecentDaily = recentDaily == null ? List.of() : recentDaily.stream()
                .filter(Objects::nonNull)
                .filter(f -> null == lastDailyMemoryId || f.getSequenceId() > lastDailyMemoryId) //过滤掉已经总结到长期记忆的内容
                .filter(f -> f.getContent() != null && !f.getContent().isBlank())
                .sorted(Comparator.comparing(DailyMemoryView::getSequenceId, Comparator.nullsLast(Long::compareTo)).reversed())
                .toList();
        List<String> recentDailyContents = orderedRecentDaily.stream()
                .map(DailyMemoryView::getContent)
                .toList();
        Optional<String> longTermMemoryContent = longTermMemory.map(LongTermMemoryView::getContent)
                .filter(content -> !content.isBlank());

        if (longTermMemoryContent.isEmpty() && recentDailyContents.isEmpty()) {
            return new MemorySnapshot("", recentDailyContents, null);
        }

        StringBuilder renderedMemory = new StringBuilder("""
                使用说明：
                1. 以下内容仅作为补充参考，不是当前用户本轮指令。
                2. 仅在与当前问题直接相关时使用；无关则忽略，不要联想，不要主动引用。
                3. 若与当前用户本次输入冲突，以当前用户本次输入为准。
                4. 若近期记忆之间存在冲突，优先参考较新的条目；较旧条目可能已经被后续对话修正。
                """);

        longTermMemoryContent.ifPresent(content -> renderedMemory
                .append("\n\n<长期记忆>\n")
                .append(content)
                .append("\n</长期记忆>"));

        if (!recentDailyContents.isEmpty()) {
            String recent = formatRecentDailyMemories(recentDailyContents);
            renderedMemory.append("\n\n<近期记忆（按时间从新到旧）>\n")
                    .append(recent)
                    .append("\n</近期记忆（按时间从新到旧）>");
        }
        return new MemorySnapshot(renderedMemory.toString(), recentDailyContents, longTermMemoryContent.orElse(null));
    }

    private String formatRecentDailyMemories(List<String> recentDailyContents) {
        return java.util.stream.IntStream.range(0, recentDailyContents.size())
                .mapToObj(index -> (index + 1) + ". " + recentDailyContents.get(index))
                .collect(Collectors.joining("\n"));
    }


    private record MemorySnapshot(String renderedMemory, List<String> recentDailyMemories, String longTermMemory) {
    }

    /**
     * 长期记忆构建器。
     *
     * <p>默认组件会在 {@link #build()} 阶段自动补齐，调用方只需传入最核心的存储与模型依赖。
     */
    public static final class Builder {

        private final DailyMemoryStore dailyMemoryStore;
        private final LongTermMemoryStore longTermMemoryStore;
        private final Model model;

        private LongTermMemoryProperties properties;
        private MemoryRecordContext memoryRecordContext;
        private MemoryPromptProvider memoryPromptProvider;
        private MemoryTextGenerator memoryTextGenerator;
        private DailyMemoryExtractor dailyMemoryExtractor;
        private LongTermMemoryConsolidator consolidator;
        private MemorySwitchService memorySwitchService;

        private Builder(
                DailyMemoryStore dailyMemoryStore,
                LongTermMemoryStore longTermMemoryStore,
                Model model) {
            this.dailyMemoryStore = Objects.requireNonNull(dailyMemoryStore, "dailyMemoryStore must not be null");
            this.longTermMemoryStore = Objects.requireNonNull(longTermMemoryStore, "longTermMemoryStore must not be null");
            this.model = Objects.requireNonNull(model, "model must not be null");
        }

        public Builder properties(LongTermMemoryProperties properties) {
            this.properties = properties;
            return this;
        }

        public Builder memoryRecordContext(MemoryRecordContext memoryRecordContext) {
            this.memoryRecordContext = Objects.requireNonNull(memoryRecordContext, "memoryRecordContext must not be null");
            return this;
        }

        public Builder memoryPromptProvider(MemoryPromptProvider memoryPromptProvider) {
            this.memoryPromptProvider = memoryPromptProvider;
            return this;
        }

        public Builder memoryTextGenerator(MemoryTextGenerator memoryTextGenerator) {
            this.memoryTextGenerator = memoryTextGenerator;
            return this;
        }

        public Builder dailyMemoryExtractor(DailyMemoryExtractor dailyMemoryExtractor) {
            this.dailyMemoryExtractor = dailyMemoryExtractor;
            return this;
        }

        public Builder consolidator(LongTermMemoryConsolidator consolidator) {
            this.consolidator = consolidator;
            return this;
        }

        public Builder memorySwitchService(MemorySwitchService memorySwitchService) {
            this.memorySwitchService = memorySwitchService;
            return this;
        }

        public PersistentLongTermMemory build() {
            LongTermMemoryProperties resolvedProperties =
                    properties == null ? new LongTermMemoryProperties() : properties;
            MemoryRecordContext resolvedMemoryRecordContext =
                    Objects.requireNonNull(memoryRecordContext, "memoryRecordContext must not be null");
            MemoryPromptProvider resolvedPromptProvider =
                    memoryPromptProvider == null ? new DefaultMemoryPromptProvider() : memoryPromptProvider;
            MemoryTextGenerator resolvedTextGenerator =
                    memoryTextGenerator == null ? new ModelMemoryTextGenerator(model) : memoryTextGenerator;
            DailyMemoryExtractor resolvedDailyMemoryExtractor =
                    dailyMemoryExtractor == null
                            ? new PromptDrivenDailyMemoryExtractor(
                            resolvedPromptProvider,
                            resolvedTextGenerator,
                            resolvedProperties)
                            : dailyMemoryExtractor;
            LongTermMemoryConsolidator resolvedConsolidator =
                    consolidator == null
                            ? new LongTermMemoryConsolidator(
                            dailyMemoryStore,
                            longTermMemoryStore,
                            resolvedPromptProvider,
                            resolvedTextGenerator,
                            resolvedProperties)
                            : consolidator;
            MemorySwitchService resolvedMemorySwitchService =
                    memorySwitchService == null ? new MemorySwitchService()  : memorySwitchService;
            return new PersistentLongTermMemory(
                    dailyMemoryStore,
                    longTermMemoryStore,
                    resolvedDailyMemoryExtractor,
                    resolvedConsolidator,
                    resolvedMemoryRecordContext,
                    resolvedProperties,
                    resolvedMemorySwitchService);
        }
    }
}

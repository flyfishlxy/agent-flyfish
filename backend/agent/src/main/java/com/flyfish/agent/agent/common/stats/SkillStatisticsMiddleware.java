package com.flyfish.agent.agent.common.stats;

import com.flyfish.agent.biz.dal.common.mapper.SkillCallStatsMapper;
import com.flyfish.agent.biz.dal.common.model.po.SkillCallStatsPO;
import io.agentscope.core.agent.Agent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.ToolResultEndEvent;
import io.agentscope.core.message.ToolResultState;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.middleware.ActingInput;
import io.agentscope.core.middleware.AgentInput;
import io.agentscope.core.middleware.MiddlewareBase;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Skill 调用统计中间件，替代已废弃的 {@code SkillStatisticsHook}。
 *
 * <p>在工具执行阶段拦截 {@code load_skill_through_path} 的显式加载并记录成败，
 * Agent 调用完成后批量 upsert 到 MySQL，同时清理内存。
 *
 * @since 2026-05-20
 */
@Slf4j
public class SkillStatisticsMiddleware implements MiddlewareBase {

    private static final String LOAD_SKILL_TOOL = "load_skill_through_path";

    private final SkillCallStatsMapper statsMapper;
    private final String agentName;
    private final boolean flushToDb;

    /** threadId → (skillId → {totalCalls, successCalls}) */
    private static final ConcurrentHashMap<String, Map<String, long[]>> THREAD_STATS =
            new ConcurrentHashMap<>();

    /** toolCallId → skillId，{@link #onActing} 缓存供 {@link ToolResultEndEvent} 匹配使用 */
    private static final ConcurrentHashMap<String, String> PENDING_SKILL_MAP =
            new ConcurrentHashMap<>();

    public SkillStatisticsMiddleware(SkillCallStatsMapper statsMapper, String agentName, boolean flushToDb) {
        this.statsMapper = statsMapper;
        this.agentName = agentName;
        this.flushToDb = flushToDb;
    }

    // ==================== MiddlewareBase ====================

    @Override
    public Flux<AgentEvent> onActing(Agent agent, RuntimeContext ctx, ActingInput input,
                                     Function<ActingInput, Flux<AgentEvent>> next) {
        cacheSkillLoads(input.toolCalls());

        return Mono.<String>deferContextual(reactiveCtx ->
                        Mono.justOrEmpty(reactiveCtx.getOrEmpty("agent.threadId")))
                .defaultIfEmpty("")
                .flatMapMany(threadId ->
                        next.apply(input)
                                .doOnNext(event -> {
                                    if (event instanceof ToolResultEndEvent e
                                            && threadId != null && !threadId.isEmpty()
                                            && LOAD_SKILL_TOOL.equals(e.getToolCallName())) {
                                        String skillId = PENDING_SKILL_MAP.remove(e.getToolCallId());
                                        if (skillId != null) {
                                            boolean success = e.getState() == ToolResultState.SUCCESS;
                                            recordSkillLoad(threadId, skillId, success);
                                        }
                                    }
                                }));
    }

    @Override
    public Flux<AgentEvent> onAgent(Agent agent, RuntimeContext ctx, AgentInput input,
                                    Function<AgentInput, Flux<AgentEvent>> next) {
        if (!flushToDb) {
            return next.apply(input);
        }

        return Mono.<String>deferContextual(reactiveCtx ->
                        Mono.justOrEmpty(reactiveCtx.getOrEmpty("agent.threadId")))
                .defaultIfEmpty("")
                .flatMapMany(threadId ->
                        next.apply(input)
                                .concatWith(createFlushMono(threadId)));
    }

    // ==================== flush ====================

    private Mono<AgentEvent> createFlushMono(String threadId) {
        if (threadId == null || threadId.isEmpty()) {
            return Mono.empty();
        }
        return Mono.fromRunnable(() -> flushStats(threadId))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorResume(e -> {
                    log.warn("Skill 统计 flush 异常: {}", e.getMessage());
                    return Mono.empty();
                })
                .then(Mono.empty());
    }

    private void flushStats(String threadId) {
        Map<String, long[]> stats = THREAD_STATS.remove(threadId);
        if (stats == null || stats.isEmpty()) {
            return;
        }
        List<SkillCallStatsPO> list = new ArrayList<>();
        stats.forEach((skillId, counts) -> {
            SkillCallStatsPO po = new SkillCallStatsPO();
            po.setSkillId(skillId);
            po.setAgentName(agentName);
            po.setTotalCalls(counts[0]);
            po.setSuccessCalls(counts[1]);
            po.setLastCalledAt(LocalDateTime.now());
            list.add(po);
        });
        try {
            statsMapper.batchUpsert(list);
            log.info("Skill 统计已写入, count={}", list.size());
        } catch (Exception e) {
            log.warn("Skill 统计写入失败: {}", e.getMessage(), e);
        }
    }

    // ==================== 统计记录 ====================

    private void cacheSkillLoads(List<ToolUseBlock> toolCalls) {
        for (ToolUseBlock tc : toolCalls) {
            if (!LOAD_SKILL_TOOL.equals(tc.getName())) {
                continue;
            }
            Map<String, Object> input = tc.getInput();
            if (input == null) {
                continue;
            }
            String skillId = (String) input.get("skillId");
            if (skillId != null && !skillId.isEmpty()) {
                PENDING_SKILL_MAP.put(tc.getId(), skillId);
            }
        }
    }

    private void recordSkillLoad(String threadId, String skillId, boolean success) {
        Map<String, long[]> threadMap = THREAD_STATS.computeIfAbsent(threadId,
                k -> new ConcurrentHashMap<>());
        threadMap.compute(skillId, (k, v) -> {
            if (v == null) {
                v = new long[]{1, success ? 1L : 0L};
            } else {
                v[0]++;
                if (!success) {
                    v[1] = 0;
                }
            }
            return v;
        });
        log.debug("Skill 显式加载已记录, skillId={}, success={}", skillId, success);
    }
}

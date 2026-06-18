package com.flyfish.agent.agent.common.stats;

import com.flyfish.agent.biz.dal.common.mapper.SkillCallStatsMapper;
import com.flyfish.agent.biz.dal.common.model.po.SkillCallStatsPO;
import io.agentscope.core.hook.*;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.skill.SkillBox;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Skill 调用统计 Hook。
 *
 * <p>两阶段统计：
 * <ul>
 *   <li><b>PreCallEvent</b>：记录当前活跃 Skill（SkillHook 已将 Skill 注入 system prompt），
 *       total_calls=1, success_calls=1（Skill 注入即视为调用成功）</li>
 *   <li><b>PostActingEvent</b>：拦截 load_skill_through_path 的调用，
 *       仅在调用失败时将 success_calls 降为 0，成功或未显式调用均保持 PreCallEvent 的 [1,1]</li>
 *   <li><b>PostCallEvent</b>：批量 upsert 到 MySQL，同时清理内存</li>
 * </ul>
 *
 * <p>这样无论 LLM 是自动使用 Skill（通过 Prompt 注入）还是显式调用 load_skill_through_path，
 *   都能正确记录到 skill_call_stats 表中。
 *
 * 
 * @since 2026-05-20
 */
@Slf4j
public class SkillStatisticsHook implements Hook {

    private static final String LOAD_SKILL_TOOL = "load_skill_through_path";

    private final SkillCallStatsMapper statsMapper;
    private final SkillBox skillBox;
    private final String agentName;
    private final boolean flushToDb;

    /** threadId → (skillId → {totalCalls, explicitLoads}) */
    private static final ConcurrentHashMap<String, Map<String, long[]>> THREAD_STATS =
            new ConcurrentHashMap<>();

    /**
     * @param statsMapper 数据访问层
     * @param skillBox    SkillBox 实例（用于查询活跃 Skill），可为 null
     * @param agentName   智能体名称
     * @param flushToDb   是否写入 DB（主 Agent 为 true，子 Agent 为 false）
     */
    public SkillStatisticsHook(SkillCallStatsMapper statsMapper, SkillBox skillBox, String agentName, boolean flushToDb) {
        this.statsMapper = statsMapper;
        this.skillBox = skillBox;
        this.agentName = agentName;
        this.flushToDb = flushToDb;
    }

    /**
     * @param statsMapper 数据访问层
     * @param flushToDb   是否写入 DB（主 Agent 为 true，子 Agent 为 false）
     * @deprecated 使用 {@link #SkillStatisticsHook(SkillCallStatsMapper, SkillBox, String, boolean)} 代替
     */
    @Deprecated
    public SkillStatisticsHook(SkillCallStatsMapper statsMapper, boolean flushToDb) {
        this(statsMapper, null, "unknown", flushToDb);
    }

    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (event instanceof PreCallEvent) {
            return recordActiveSkills(event);
        } else if (event instanceof PostActingEvent pae) {
            ToolUseBlock toolUse = pae.getToolUse();
            if (toolUse != null && LOAD_SKILL_TOOL.equals(toolUse.getName())) {
                return recordIfSkillLoad(pae, event);
            }
        } else if (event instanceof PostCallEvent pce && flushToDb) {
            return flushStats(pce, event);
        }
        return Mono.just(event);
    }

    /**
     * PreCallEvent 时记录当前所有活跃的 Skill。
     * SkillHook（优先级 85）已在此事件前将 Skill 信息注入 system prompt。
     * <p>
     * total_calls = 1：Skill 已通过自动注入方式呈现给 LLM
     * explicit_loads = 0：尚未被 load_skill_through_path 显式加载
     */
    private <T extends HookEvent> Mono<T> recordActiveSkills(T event) {
        if (skillBox == null) {
            return Mono.just(event);
        }
        return Mono.deferContextual(ctx -> {
            String threadId = ctx.getOrDefault("agent.threadId", null);
            if (threadId == null) {
                log.warn("threadId 为空，跳过 PreCallEvent Skill 记录");
                return Mono.just(event);
            }

            Set<String> activeSkillIds = skillBox.getAllSkillIds();
            if (activeSkillIds.isEmpty()) {
                return Mono.just(event);
            }

            Map<String, long[]> threadMap = THREAD_STATS.computeIfAbsent(threadId,
                    k -> new ConcurrentHashMap<>());
            for (String skillId : activeSkillIds) {
                // Skill 已注入 system prompt，记为一次调用且默认成功
                threadMap.putIfAbsent(skillId, new long[]{1, 1});
            }
            log.debug("PreCallEvent 记录活跃 Skill, count={}, skills={}", activeSkillIds.size(), activeSkillIds);
            return Mono.just(event);
        });
    }

    /**
     * 如果当前工具是 load_skill_through_path，记录 skillId 和成败。
     * 通过 Reactor context 获取 threadId。
     * <p>
     * 如果该 Skill 已在 PreCallEvent 阶段被记录为活跃，则累加 explicit_load 计数；
     * 否则新建条目（兜底，理论上不应发生）。
     */
    private <T extends HookEvent> Mono<T> recordIfSkillLoad(PostActingEvent pae, T event) {
        Map<String, Object> input = pae.getToolUse().getInput();
        if (input == null) {
            return Mono.just(event);
        }

        String skillId = (String) input.get("skillId");
        if (skillId == null || skillId.isEmpty()) {
            return Mono.just(event);
        }

        boolean success = isSuccess(pae.getToolResult());

        return Mono.deferContextual(ctx -> {
            String threadId = ctx.getOrDefault("agent.threadId", null);
            if (threadId != null) {
                Map<String, long[]> threadMap = THREAD_STATS.computeIfAbsent(threadId,
                        k -> new ConcurrentHashMap<>());
                threadMap.compute(skillId, (k, v) -> {
                    if (v == null) {
                        // 兜底：PreCallEvent 未记录时，显式加载成功才算
                        v = new long[]{1, success ? 1L : 0L};
                    } else if (!success) {
                        // PreCallEvent 默认 [1,1]，只在显式加载失败时标为 0
                        v[1] = 0;
                    }
                    // 显式加载成功：保持 PreCallEvent 的 [1,1]，不做变更
                    return v;
                });
                log.debug("Skill 显式加载已记录, skillId={}, success={}", skillId, success);
            } else {
                log.warn("threadId 为空，跳过 skill 显式加载统计, skillId={}", skillId);
            }
            return Mono.just(event);
        });
    }

    /**
     * 判断工具调用是否成功。
     * load_skill_through_path 成功时返回 "Successfully loaded..." 开头的文本，
     * 失败时返回 "Error: ..." 开头的文本。
     */
    private boolean isSuccess(ToolResultBlock result) {
        if (result == null) {
            return false;
        }
        if (result.getOutput() == null || result.getOutput().isEmpty()) {
            return false;
        }
        if (result.getOutput().get(0) instanceof TextBlock tb) {
            return tb.getText().startsWith("Successfully loaded");
        }
        return false;
    }

    /**
     * Agent 调用完成后，将当前线程的统计数据批量写入 MySQL。
     */
    private <T extends HookEvent> Mono<T> flushStats(PostCallEvent pce, T event) {
        return Mono.deferContextual(ctx -> {
            String threadId = ctx.getOrDefault("agent.threadId", null);
            if (threadId == null) {
                return Mono.just(event);
            }

            Map<String, long[]> stats = THREAD_STATS.remove(threadId);
            if (stats == null || stats.isEmpty()) {
                return Mono.just(event);
            }

            return Mono.fromRunnable(() -> {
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
                    })
                    .subscribeOn(Schedulers.boundedElastic())
                    .then(Mono.just(event));
        });
    }
}

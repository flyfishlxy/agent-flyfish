package com.flyfish.agent.web.controller.mainagent;

import com.flyfish.agent.agent.agui.AgentStreamContent;
import com.flyfish.agent.agent.agui.MyAguiRequestProcessor;
import com.flyfish.agent.biz.dal.common.model.dto.AutomationRunDTO;
import com.flyfish.agent.biz.dal.common.model.dto.AutomationTaskDTO;
import com.flyfish.agent.biz.dal.common.service.AutomationStoreService;
import com.flyfish.agent.infrastructure.context.UserContext;
import com.flyfish.agent.infrastructure.domain.Result;
import com.github.f4b6a3.ulid.UlidCreator;
import io.agentscope.core.agui.event.AguiEvent.RunError;
import io.agentscope.core.agui.model.AguiMessage;
import io.agentscope.core.agui.model.RunAgentInput;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.http.MediaType;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.web.bind.annotation.*;

import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * 自动化任务管理 Controller：定时/周期任务的 CRUD、运行、查询和历史。
 * <p>
 * 真实可用能力：
 * <ul>
 *   <li>持久化到 MySQL（automation_task / automation_run），重启不丢，按用户隔离</li>
 *   <li>triggerRun 真正调用主智能体执行用户 prompt，提取回复文本到 run.output</li>
 *   <li>Spring TaskScheduler cron 调度：active 注册、paused/delete 取消，启动自动恢复</li>
 *   <li>运行记录分页 + 状态筛选 + 单条详情/删除 + 任务统计 + 全局运行中轮询</li>
 * </ul>
 *
 * @since 2026-06-11
 */
@Slf4j
@RestController
@RequestMapping("/api/ai/automations")
public class AutomationController implements DisposableBean {

    /** 默认 Agent ID，与 MainAgentConfig 一致（mainAgent） */
    private static final String DEFAULT_AGENT_ID = "mainAgent";
    /** 默认 cron 表达式：每小时整点（Spring 6 段格式） */
    private static final String DEFAULT_CRON = "0 0 * * * *";
    /** 任务执行超时（毫秒），防止 AgentScope 卡住时永不结束 */
    private static final long RUN_TIMEOUT_MS = 60_000L * 10;
    /** 运行详情中 output 最大保留长度（避免内存爆） */
    private static final int MAX_OUTPUT_CHARS = 32_000;

    // ─── 依赖 ────────────────────────────────────────────────────────

    private final MyAguiRequestProcessor aguiRequestProcessor;
    private final TaskScheduler taskScheduler;
    private final AutomationStoreService store;

    // ─── 状态 ────────────────────────────────────────────────────────

    /** taskId -> 已注册的 cron 任务，便于取消 */
    private final Map<String, ScheduledFuture<?>> scheduledJobs = new ConcurrentHashMap<>();

    /** 单线程执行器：每条任务在自己的 Future 里跑 AGUI，无需阻塞 controller 线程 */
    private final ExecutorService runExecutor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "automation-runner");
        t.setDaemon(true);
        return t;
    });

    // ─── 构造 ────────────────────────────────────────────────────────

    public AutomationController(MyAguiRequestProcessor aguiRequestProcessor,
                                TaskScheduler taskScheduler,
                                AutomationStoreService store) {
        this.aguiRequestProcessor = aguiRequestProcessor;
        this.taskScheduler = taskScheduler;
        this.store = store;
    }

    /** 启动时恢复：加载所有 active 任务重新注册调度，并清理遗留 running 状态 */
    @PostConstruct
    public void init() {
        try {
            List<AutomationTaskDTO> tasks = store.listAllTasks();
            for (AutomationTaskDTO task : tasks) {
                store.markTaskRunningFailed(task.getId());
                if ("active".equals(task.getStatus())) {
                    registerSchedule(task);
                }
            }
            log.info("Automation scheduler restored: {} tasks loaded, {} active registered",
                    tasks.size(), tasks.stream().filter(t -> "active".equals(t.getStatus())).count());
        } catch (Exception e) {
            log.error("Failed to restore automation schedules on startup: {}", e.getMessage(), e);
        }
    }

    @Override
    public void destroy() {
        runExecutor.shutdownNow();
        scheduledJobs.values().forEach(f -> f.cancel(false));
        scheduledJobs.clear();
    }

    // ═════════════════════════════════════════════════════════════════
    //  请求 VO
    // ═════════════════════════════════════════════════════════════════

    @Data
    public static class CreateAutomationRequest {
        private String name;
        private String description;
        private String type;
        private String schedule;
        private String scheduleLabel;
        private String prompt;
    }

    @Data
    public static class UpdateAutomationRequest {
        private String name;
        private String description;
        private String type;
        private String schedule;
        private String scheduleLabel;
        private String prompt;
        private String status;
    }

    /** 分页响应 */
    @Data
    public static class PageResponse<T> {
        private List<T> items;
        private long total;
        private int page;
        private int size;
    }

    /** 单个任务运行统计 */
    @Data
    public static class RunStats {
        private int total;
        private int success;
        private int failed;
        private long avgDurationMs;
        private double successRate;
        private List<AutomationRunDTO> recent;
    }

    // ═════════════════════════════════════════════════════════════════
    //  Task APIs
    // ═════════════════════════════════════════════════════════════════

    @GetMapping(value = "/list", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<List<AutomationTaskDTO>> listAutomations() {
        List<AutomationTaskDTO> tasks = store.listTasks(currentUserId());
        tasks.forEach(this::fillNextRunAt);
        return Result.success(tasks);
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<AutomationTaskDTO> getAutomation(@PathVariable String id) {
        AutomationTaskDTO task = store.getTask(id);
        if (task == null) return Result.fail("自动化任务不存在");
        fillNextRunAt(task);
        return Result.success(task);
    }

    @PostMapping(value = "/create",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<AutomationTaskDTO> createAutomation(@RequestBody CreateAutomationRequest req) {
        if (req.getName() == null || req.getName().isBlank()) return Result.fail("任务名称不能为空");
        if (req.getPrompt() == null || req.getPrompt().isBlank()) return Result.fail("任务提示词不能为空");
        String cron = req.getSchedule() == null || req.getSchedule().isBlank() ? DEFAULT_CRON : req.getSchedule();
        if (parseCronExpression(cron) == null) return Result.fail("cron 表达式不合法: " + cron);

        AutomationTaskDTO task = store.createTask(currentUserId(), req.getName().trim(),
                req.getDescription(), req.getType(), cron, req.getScheduleLabel(), req.getPrompt().trim());
        registerSchedule(task);
        log.info("Automation task created: id={}, name={}, cron={}", task.getId(), task.getName(), task.getSchedule());
        return Result.success(task);
    }

    @PutMapping(value = "/{id}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<AutomationTaskDTO> updateAutomation(@PathVariable String id, @RequestBody UpdateAutomationRequest req) {
        AutomationTaskDTO existing = store.getTask(id);
        if (existing == null) return Result.fail("自动化任务不存在");
        if (req.getSchedule() != null && parseCronExpression(req.getSchedule()) == null) {
            return Result.fail("cron 表达式不合法: " + req.getSchedule());
        }

        AutomationTaskDTO task = store.updateTask(id, req.getName(), req.getDescription(), req.getType(),
                req.getSchedule(), req.getScheduleLabel(), req.getPrompt(), req.getStatus());
        reregisterSchedule(task);
        log.info("Automation task updated: id={}, status={}", task.getId(), task.getStatus());
        return Result.success(task);
    }

    @DeleteMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<Void> deleteAutomation(@PathVariable String id) {
        if (!store.deleteTask(id)) return Result.fail("自动化任务不存在");
        ScheduledFuture<?> job = scheduledJobs.remove(id);
        if (job != null) job.cancel(false);
        log.info("Automation task deleted: id={}", id);
        return Result.success();
    }

    @PatchMapping(value = "/{id}/toggle", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<AutomationTaskDTO> toggleAutomation(@PathVariable String id) {
        AutomationTaskDTO task = store.getTask(id);
        if (task == null) return Result.fail("自动化任务不存在");
        String newStatus = "active".equals(task.getStatus()) ? "paused" : "active";
        AutomationTaskDTO updated = store.updateTask(id, null, null, null, null, null, null, newStatus);
        reregisterSchedule(updated);
        log.info("Automation task toggled: id={}, newStatus={}", id, newStatus);
        return Result.success(updated);
    }

    /** 任务运行统计（最近 10 次 + 整体统计） */
    @GetMapping(value = "/{id}/stats", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<RunStats> getRunStats(@PathVariable String id) {
        AutomationTaskDTO task = store.getTask(id);
        if (task == null) return Result.fail("自动化任务不存在");
        List<AutomationRunDTO> recent = store.listRuns(id, null, 1, 10);
        // 全量统计需单独查 count，这里用任务表缓存计数 + 最近10条
        RunStats stats = new RunStats();
        stats.setTotal(task.getTotalRuns());
        stats.setSuccess(task.getSuccessRuns());
        stats.setFailed(task.getFailedRuns());
        long counted = recent.stream().filter(r -> r.getDurationMs() != null).count();
        long avg = recent.stream().filter(r -> r.getDurationMs() != null).mapToLong(AutomationRunDTO::getDurationMs).sum();
        stats.setAvgDurationMs(counted == 0 ? 0 : avg / counted);
        stats.setSuccessRate(task.getTotalRuns() == 0 ? 0 :
                Math.round(task.getSuccessRuns() * 10000.0 / task.getTotalRuns()) / 100.0);
        stats.setRecent(recent);
        return Result.success(stats);
    }

    // ═════════════════════════════════════════════════════════════════
    //  Run APIs
    // ═════════════════════════════════════════════════════════════════

    /** 手动触发一次执行。立即返回 running 快照，真正执行在后台线程。 */
    @PostMapping(value = "/{id}/run", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<AutomationRunDTO> triggerRun(@PathVariable String id) {
        AutomationTaskDTO task = store.getTask(id);
        if (task == null) return Result.fail("自动化任务不存在");
        AutomationRunDTO run = kickOffRun(task, "manual");
        return Result.success(run);
    }

    @GetMapping(value = "/{id}/runs/{runId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<AutomationRunDTO> getRunDetail(@PathVariable String id, @PathVariable String runId) {
        AutomationRunDTO run = store.getRun(runId);
        if (run == null || !run.getTaskId().equals(id)) return Result.fail("运行记录不存在");
        return Result.success(run);
    }

    @DeleteMapping(value = "/{id}/runs/{runId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<Void> deleteRun(@PathVariable String id, @PathVariable String runId) {
        AutomationRunDTO run = store.getRun(runId);
        if (run == null || !run.getTaskId().equals(id)) return Result.fail("运行记录不存在");
        store.deleteRun(runId);
        return Result.success();
    }

    /** 分页 + 状态筛选查询 run 列表 */
    @GetMapping(value = "/{id}/runs", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<PageResponse<AutomationRunDTO>> listRuns(
            @PathVariable String id,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (size <= 0 || size > 200) size = 20;
        if (page <= 0) page = 1;
        List<AutomationRunDTO> items = store.listRuns(id, status, page, size);
        long total = store.countRuns(id, status);

        PageResponse<AutomationRunDTO> resp = new PageResponse<>();
        resp.setItems(items);
        resp.setTotal(total);
        resp.setPage(page);
        resp.setSize(size);
        return Result.success(resp);
    }

    /** 全局运行中的 run（前端轮询） */
    @GetMapping(value = "/runs/active", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<List<AutomationRunDTO>> listActiveRuns() {
        // 只关注当前用户的任务的运行中记录
        List<AutomationTaskDTO> tasks = store.listTasks(currentUserId());
        List<AutomationRunDTO> active = new ArrayList<>();
        for (AutomationTaskDTO task : tasks) {
            List<AutomationRunDTO> runs = store.listRuns(task.getId(), "running", 1, 50);
            active.addAll(runs);
        }
        return Result.success(active);
    }

    // ═════════════════════════════════════════════════════════════════
    //  内部：调度 / 执行
    // ═════════════════════════════════════════════════════════════════

    /** 启动一次新 run：创建快照 + 落库 + 推到后台执行线程。 */
    private AutomationRunDTO kickOffRun(AutomationTaskDTO task, String triggerType) {
        boolean conversation = "conversation".equals(task.getType());
        AutomationRunDTO run = new AutomationRunDTO();
        run.setId("run_" + UlidCreator.getMonotonicUlid());
        run.setTaskId(task.getId());
        run.setUserId(task.getUserId());
        run.setStatus("running");
        run.setTriggerType(triggerType);
        run.setAgentId(resolveAgentId());
        run.setThreadId(conversation ? task.getId() : ("athread_" + UlidCreator.getMonotonicUlid()));
        run.setStartedAt(LocalDateTime.now());

        // 落库 running 快照
        store.createRun(run);
        // 更新任务计数
        int total = task.getTotalRuns() + 1;
        store.updateTaskStats(task.getId(), total, task.getSuccessRuns(), task.getFailedRuns(), LocalDateTime.now());

        // 异步执行
        AutomationTaskDTO taskSnapshot = task;
        taskSnapshot.setTotalRuns(total);
        runExecutor.submit(() -> executeRun(taskSnapshot, run));
        return run;
    }

    /** 真正执行一次：同步订阅 Flux<AguiEvent>，合并消息，提取 output，落库结果。 */
    private void executeRun(AutomationTaskDTO task, AutomationRunDTO run) {
        long startedAtMs = System.currentTimeMillis();
        try {
            AgentStreamContent streamContent = new AgentStreamContent(run.getThreadId(), run.getId(), "automation");
            AguiMessage userMsg = AguiMessage.userMessage(
                    "msg_" + UlidCreator.getMonotonicUlid(), task.getPrompt());
            RunAgentInput input = RunAgentInput.builder()
                    .threadId(run.getThreadId())
                    .runId(run.getId())
                    .messages(Collections.singletonList(userMsg))
                    .build();

            MyAguiRequestProcessor.ProcessResult result =
                    aguiRequestProcessor.process(input, null, resolveAgentId(), streamContent);

            CountDownLatch latch = new CountDownLatch(1);
            StringBuilder errorBuf = new StringBuilder();

            result.events().subscribe(
                    ev -> {
                        if (ev instanceof RunError re && re.message() != null) {
                            errorBuf.append(re.message());
                        }
                    },
                    error -> {
                        if (errorBuf.length() == 0 && error.getMessage() != null) {
                            errorBuf.append(error.getMessage());
                        }
                        latch.countDown();
                    },
                    latch::countDown
            );

            if (!latch.await(RUN_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                if (errorBuf.length() == 0) errorBuf.append("执行超时（").append(RUN_TIMEOUT_MS / 1000).append("s）");
                try { result.agent().interrupt(); } catch (Exception ignore) {}
            }

            long durationMs = System.currentTimeMillis() - startedAtMs;
            String output = extractAssistantText(streamContent.mergeMsg());

            boolean success = errorBuf.length() == 0 && output != null && !output.isEmpty();
            run.setOutput(truncate(output));
            run.setDurationMs(durationMs);
            run.setCompletedAt(LocalDateTime.now());
            run.setError(success ? null : errorBuf.toString());
            run.setStatus(success ? "completed" : "failed");
            run.setResult(success ? "执行成功" : ("执行失败：" + (errorBuf.length() == 0 ? "无回复内容" : errorBuf)));

            // 落库结果
            store.updateRun(run);
            store.updateTaskStats(task.getId(), task.getTotalRuns(),
                    task.getSuccessRuns() + (success ? 1 : 0),
                    task.getFailedRuns() + (success ? 0 : 1),
                    LocalDateTime.now());

            log.info("Automation run {} finished: status={}, durationMs={}, outputLen={}",
                    run.getId(), run.getStatus(), run.getDurationMs(),
                    run.getOutput() == null ? 0 : run.getOutput().length());
        } catch (Throwable t) {
            run.setStatus("failed");
            run.setError(t.getClass().getSimpleName() + ": "
                    + (t.getMessage() == null ? "未知异常" : t.getMessage()));
            run.setResult("执行失败：" + run.getError());
            run.setCompletedAt(LocalDateTime.now());
            run.setDurationMs(System.currentTimeMillis() - startedAtMs);
            store.updateRun(run);
            store.updateTaskStats(task.getId(), task.getTotalRuns(),
                    task.getSuccessRuns(), task.getFailedRuns() + 1, LocalDateTime.now());
            log.error("Automation run {} failed: {}", run.getId(), t.getMessage(), t);
        }
    }

    private String resolveAgentId() {
        return DEFAULT_AGENT_ID;
    }

    /** 解析 cron；非法时返回 null。兼容 5 段 Quartz 格式（自动补秒）。 */
    private static CronExpression parseCronExpression(String cron) {
        try {
            return CronExpression.parse(normalizeCron(cron));
        } catch (Exception e) {
            return null;
        }
    }

    /** 5 段 Quartz cron 补秒为 6 段 Spring 格式 */
    private static String normalizeCron(String cron) {
        if (cron == null) return null;
        String trimmed = cron.trim();
        String[] parts = trimmed.split("\\s+");
        if (parts.length == 5) {
            return "0 " + trimmed;
        }
        return trimmed;
    }

    /** 注册或取消该 task 的调度（仅 active 时注册） */
    private void reregisterSchedule(AutomationTaskDTO task) {
        ScheduledFuture<?> existing = scheduledJobs.remove(task.getId());
        if (existing != null) existing.cancel(false);
        registerSchedule(task);
    }

    private void registerSchedule(AutomationTaskDTO task) {
        if (!"active".equals(task.getStatus())) {
            fillNextRunAt(task);
            return;
        }
        if (parseCronExpression(task.getSchedule()) == null) {
            log.warn("Skip schedule registration: invalid cron {} for task {}", task.getSchedule(), task.getId());
            fillNextRunAt(task);
            return;
        }
        try {
            ScheduledFuture<?> future = taskScheduler.schedule(
                    () -> triggerScheduled(task.getId()),
                    new CronTrigger(normalizeCron(task.getSchedule())));
            scheduledJobs.put(task.getId(), future);
            fillNextRunAt(task);
            log.info("Schedule registered: task={}, cron={}", task.getId(), task.getSchedule());
        } catch (Exception e) {
            log.error("Failed to register schedule for task {}: {}", task.getId(), e.getMessage());
        }
    }

    private void triggerScheduled(String taskId) {
        AutomationTaskDTO task = store.getTask(taskId);
        if (task == null || !"active".equals(task.getStatus())) return;
        try {
            kickOffRun(task, "scheduled");
        } catch (Exception e) {
            log.error("Scheduled trigger failed: task={}, err={}", taskId, e.getMessage(), e);
        }
    }

    /** 填 nextRunAt 字段（仅用于展示） */
    private void fillNextRunAt(AutomationTaskDTO task) {
        if (!"active".equals(task.getStatus())) { task.setNextRunAt(null); return; }
        CronExpression expr = parseCronExpression(task.getSchedule());
        if (expr == null) { task.setNextRunAt(null); return; }
        try {
            task.setNextRunAt(expr.next(LocalDateTime.now()));
        } catch (Exception e) {
            task.setNextRunAt(null);
        }
    }

    private static String currentUserId() {
        String userId = UserContext.getCurrentUserId();
        return userId == null ? "" : userId;
    }

    /** 从合并后的消息列表里提取 Assistant 的所有 TextBlock 文本拼接。 */
    private static String extractAssistantText(List<Msg> msgs) {
        if (msgs == null || msgs.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (Msg m : msgs) {
            if (m.getRole() != MsgRole.ASSISTANT) continue;
            List<ContentBlock> blocks = m.getContent();
            if (blocks == null) continue;
            for (ContentBlock b : blocks) {
                if (b instanceof TextBlock tb && tb.getText() != null && !tb.getText().isEmpty()) {
                    if (sb.length() > 0) sb.append("\n\n");
                    sb.append(tb.getText());
                }
            }
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private static String truncate(String s) {
        if (s == null) return null;
        if (s.length() <= MAX_OUTPUT_CHARS) return s;
        return s.substring(0, MAX_OUTPUT_CHARS) + "\n\n…（输出超过 " + MAX_OUTPUT_CHARS + " 字符，已截断）";
    }
}

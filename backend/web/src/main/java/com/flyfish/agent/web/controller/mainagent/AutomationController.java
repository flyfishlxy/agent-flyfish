package com.flyfish.agent.web.controller.mainagent;

import com.flyfish.agent.infrastructure.domain.Result;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 自动化任务管理 Controller，提供定时/周期性任务的 CRUD 与运行记录。
 * <p>
 * 数据暂存内存，后续可迁移到 MySQL 持久化。
 *
 * 
 * @since 2026-06-11
 */
@Slf4j
@RestController
@RequestMapping("/api/ai/automations")
public class AutomationController {

    private final Map<String, AutomationTask> taskStore = new ConcurrentHashMap<>();
    private final Map<String, List<AutomationRun>> runStore = new ConcurrentHashMap<>();
    private final AtomicLong idGenerator = new AtomicLong(1);

    // ─── VO ─────────────────────────────────────────────────────────

    @Data
    public static class AutomationTask {
        private String id;
        private String name;
        private String description;
        /** standalone=独立自动化 / conversation=对话自动化 */
        private String type;
        /** cron 表达式 */
        private String schedule;
        /** 调度描述（如 "每小时"、"每天 09:00"） */
        private String scheduleLabel;
        private String prompt;
        /** active / paused */
        private String status;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private int totalRuns;
        private int successRuns;
        private int failedRuns;
        private LocalDateTime lastRunAt;
    }

    @Data
    public static class AutomationRun {
        private String id;
        private String taskId;
        /** running / completed / failed */
        private String status;
        private String result;
        private LocalDateTime startedAt;
        private LocalDateTime completedAt;
    }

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

    // ─── API ────────────────────────────────────────────────────────

    /**
     * 查询自动化任务列表
     */
    @GetMapping(value = "/list", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<List<AutomationTask>> listAutomations() {
        List<AutomationTask> tasks = new ArrayList<>(taskStore.values());
        tasks.sort(Comparator.comparing(AutomationTask::getCreatedAt).reversed());
        return Result.success(tasks);
    }

    /**
     * 查询单个自动化任务详情
     */
    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<AutomationTask> getAutomation(@PathVariable String id) {
        AutomationTask task = taskStore.get(id);
        if (task == null) {
            return Result.fail("自动化任务不存在");
        }
        return Result.success(task);
    }

    /**
     * 创建自动化任务
     */
    @PostMapping(value = "/create", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<AutomationTask> createAutomation(@RequestBody CreateAutomationRequest request) {
        if (request.getName() == null || request.getName().isBlank()) {
            return Result.fail("任务名称不能为空");
        }
        if (request.getPrompt() == null || request.getPrompt().isBlank()) {
            return Result.fail("任务提示词不能为空");
        }

        AutomationTask task = new AutomationTask();
        task.setId("auto_" + idGenerator.getAndIncrement());
        task.setName(request.getName());
        task.setDescription(request.getDescription() != null ? request.getDescription() : "");
        task.setType(request.getType() != null ? request.getType() : "standalone");
        task.setSchedule(request.getSchedule() != null ? request.getSchedule() : "0 */1 * * *");
        task.setScheduleLabel(request.getScheduleLabel() != null ? request.getScheduleLabel() : "每小时");
        task.setPrompt(request.getPrompt());
        task.setStatus("active");
        task.setCreatedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        task.setTotalRuns(0);
        task.setSuccessRuns(0);
        task.setFailedRuns(0);

        taskStore.put(task.getId(), task);
        runStore.put(task.getId(), new ArrayList<>());

        log.info("Automation task created: id={}, name={}", task.getId(), task.getName());
        return Result.success(task);
    }

    /**
     * 更新自动化任务
     */
    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<AutomationTask> updateAutomation(@PathVariable String id, @RequestBody UpdateAutomationRequest request) {
        AutomationTask task = taskStore.get(id);
        if (task == null) {
            return Result.fail("自动化任务不存在");
        }

        if (request.getName() != null) task.setName(request.getName());
        if (request.getDescription() != null) task.setDescription(request.getDescription());
        if (request.getType() != null) task.setType(request.getType());
        if (request.getSchedule() != null) task.setSchedule(request.getSchedule());
        if (request.getScheduleLabel() != null) task.setScheduleLabel(request.getScheduleLabel());
        if (request.getPrompt() != null) task.setPrompt(request.getPrompt());
        if (request.getStatus() != null) task.setStatus(request.getStatus());
        task.setUpdatedAt(LocalDateTime.now());

        log.info("Automation task updated: id={}, name={}", task.getId(), task.getName());
        return Result.success(task);
    }

    /**
     * 删除自动化任务
     */
    @DeleteMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<Void> deleteAutomation(@PathVariable String id) {
        AutomationTask removed = taskStore.remove(id);
        runStore.remove(id);
        if (removed == null) {
            return Result.fail("自动化任务不存在");
        }
        log.info("Automation task deleted: id={}, name={}", id, removed.getName());
        return Result.success();
    }

    /**
     * 启用/暂停自动化任务
     */
    @PatchMapping(value = "/{id}/toggle", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<AutomationTask> toggleAutomation(@PathVariable String id) {
        AutomationTask task = taskStore.get(id);
        if (task == null) {
            return Result.fail("自动化任务不存在");
        }
        task.setStatus("active".equals(task.getStatus()) ? "paused" : "active");
        task.setUpdatedAt(LocalDateTime.now());
        log.info("Automation task toggled: id={}, newStatus={}", id, task.getStatus());
        return Result.success(task);
    }

    /**
     * 手动触发一次自动化任务运行
     */
    @PostMapping(value = "/{id}/run", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<AutomationRun> triggerRun(@PathVariable String id) {
        AutomationTask task = taskStore.get(id);
        if (task == null) {
            return Result.fail("自动化任务不存在");
        }

        AutomationRun run = new AutomationRun();
        run.setId("run_" + idGenerator.getAndIncrement());
        run.setTaskId(id);
        run.setStatus("running");
        run.setStartedAt(LocalDateTime.now());

        List<AutomationRun> runs = runStore.computeIfAbsent(id, k -> new ArrayList<>());
        runs.add(0, run);

        // 更新任务统计
        task.setTotalRuns(task.getTotalRuns() + 1);
        task.setLastRunAt(LocalDateTime.now());

        // 模拟异步执行：1秒后标记完成
        // TODO: 实际场景应通过 AgentScope SDK 触发智能体执行
        new Timer().schedule(new TimerTask() {
            @Override
            public void run() {
                run.setStatus("completed");
                run.setCompletedAt(LocalDateTime.now());
                run.setResult("手动触发执行完成");
                task.setSuccessRuns(task.getSuccessRuns() + 1);
            }
        }, 1000);

        log.info("Automation task triggered: id={}, runId={}", id, run.getId());
        return Result.success(run);
    }

    /**
     * 查询自动化任务的运行记录
     */
    @GetMapping(value = "/{id}/runs", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<List<AutomationRun>> listRuns(@PathVariable String id) {
        List<AutomationRun> runs = runStore.getOrDefault(id, List.of());
        return Result.success(runs);
    }
}

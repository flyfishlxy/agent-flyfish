package com.flyfish.agent.biz.dal.common.service;

import com.flyfish.agent.biz.dal.common.mapper.AutomationRunMapper;
import com.flyfish.agent.biz.dal.common.mapper.AutomationTaskMapper;
import com.flyfish.agent.biz.dal.common.model.dto.AutomationRunDTO;
import com.flyfish.agent.biz.dal.common.model.dto.AutomationTaskDTO;
import com.flyfish.agent.biz.dal.common.model.po.AutomationRunPO;
import com.flyfish.agent.biz.dal.common.model.po.AutomationTaskPO;
import com.github.f4b6a3.ulid.UlidCreator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 自动化任务与运行记录的持久化服务。
 * <p>
 * 封装 PO↔DTO 转换，供 web 层 AutomationController 使用。
 *
 * @since 2026-08-19
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AutomationStoreService {

    private final AutomationTaskMapper taskMapper;
    private final AutomationRunMapper runMapper;

    // ─── Task ──────────────────────────────────────────────────────

    public AutomationTaskDTO createTask(String userId, String name, String description, String type,
                                        String schedule, String scheduleLabel, String prompt) {
        LocalDateTime now = LocalDateTime.now();
        AutomationTaskPO po = new AutomationTaskPO();
        po.setId(UlidCreator.getMonotonicUlid().toString());
        po.setUserId(userId);
        po.setName(name);
        po.setDescription(description == null ? "" : description);
        po.setType(type == null || type.isBlank() ? "standalone" : type);
        po.setSchedule(schedule == null || schedule.isBlank() ? "0 0 * * * *" : schedule);
        po.setScheduleLabel(scheduleLabel == null ? po.getSchedule() : scheduleLabel);
        po.setPrompt(prompt);
        po.setStatus("active");
        po.setTotalRuns(0);
        po.setSuccessRuns(0);
        po.setFailedRuns(0);
        po.setGmtCreated(now);
        po.setGmtModified(now);
        po.setIsDeleted(0);
        taskMapper.insert(po);
        return toTaskDTO(po);
    }

    public AutomationTaskDTO getTask(String id) {
        AutomationTaskPO po = taskMapper.selectById(id);
        return po == null ? null : toTaskDTO(po);
    }

    public List<AutomationTaskDTO> listTasks(String userId) {
        return taskMapper.selectByUserId(userId).stream().map(this::toTaskDTO).toList();
    }

    /** 所有未删除任务（启动恢复调度用） */
    public List<AutomationTaskDTO> listAllTasks() {
        return taskMapper.selectAllActive().stream().map(this::toTaskDTO).toList();
    }

    public AutomationTaskDTO updateTask(String id, String name, String description, String type,
                                        String schedule, String scheduleLabel, String prompt, String status) {
        AutomationTaskPO po = taskMapper.selectById(id);
        if (po == null) return null;
        if (name != null) po.setName(name);
        if (description != null) po.setDescription(description);
        if (type != null) po.setType(type);
        if (schedule != null) po.setSchedule(schedule);
        if (scheduleLabel != null) po.setScheduleLabel(scheduleLabel);
        if (prompt != null) po.setPrompt(prompt);
        if (status != null) po.setStatus(status);
        po.setGmtModified(LocalDateTime.now());
        taskMapper.updateById(po);
        return toTaskDTO(po);
    }

    public boolean deleteTask(String id) {
        return taskMapper.deleteById(id) > 0;
    }

    public void updateTaskStats(String id, int totalRuns, int successRuns, int failedRuns, LocalDateTime lastRunAt) {
        taskMapper.updateRunStats(id, totalRuns, successRuns, failedRuns, lastRunAt);
    }

    // ─── Run ───────────────────────────────────────────────────────

    public AutomationRunDTO createRun(AutomationRunDTO dto) {
        AutomationRunPO po = new AutomationRunPO();
        po.setId(dto.getId());
        po.setTaskId(dto.getTaskId());
        po.setUserId(dto.getUserId());
        po.setStatus(dto.getStatus());
        po.setTriggerType(dto.getTriggerType());
        po.setThreadId(dto.getThreadId());
        po.setAgentId(dto.getAgentId());
        po.setStartedAt(dto.getStartedAt());
        po.setGmtCreated(LocalDateTime.now());
        runMapper.insert(po);
        return toRunDTO(po);
    }

    public AutomationRunDTO getRun(String runId) {
        AutomationRunPO po = runMapper.selectById(runId);
        return po == null ? null : toRunDTO(po);
    }

    /** 更新运行结果（状态/输出/耗时） */
    public void updateRun(AutomationRunDTO dto) {
        AutomationRunPO po = new AutomationRunPO();
        po.setId(dto.getId());
        po.setStatus(dto.getStatus());
        po.setOutput(dto.getOutput());
        po.setResult(dto.getResult());
        po.setError(dto.getError());
        po.setCompletedAt(dto.getCompletedAt());
        po.setDurationMs(dto.getDurationMs());
        runMapper.updateById(po);
    }

    public List<AutomationRunDTO> listRuns(String taskId, String status, int page, int size) {
        int offset = (page - 1) * size;
        return runMapper.selectByTaskId(taskId, status, offset, size).stream().map(this::toRunDTO).toList();
    }

    public long countRuns(String taskId, String status) {
        return runMapper.countByTaskId(taskId, status);
    }

    public boolean deleteRun(String runId) {
        return runMapper.deleteById(runId) > 0;
    }

    /** 启动恢复时，把某任务下遗留的 running 状态置为 failed */
    public void markTaskRunningFailed(String taskId) {
        runMapper.markTaskRunningFailed(taskId, LocalDateTime.now());
    }

    // ─── 转换 ──────────────────────────────────────────────────────

    private AutomationTaskDTO toTaskDTO(AutomationTaskPO po) {
        AutomationTaskDTO dto = new AutomationTaskDTO();
        dto.setId(po.getId());
        dto.setUserId(po.getUserId());
        dto.setName(po.getName());
        dto.setDescription(po.getDescription());
        dto.setType(po.getType());
        dto.setSchedule(po.getSchedule());
        dto.setScheduleLabel(po.getScheduleLabel());
        dto.setPrompt(po.getPrompt());
        dto.setStatus(po.getStatus());
        dto.setTotalRuns(po.getTotalRuns() == null ? 0 : po.getTotalRuns());
        dto.setSuccessRuns(po.getSuccessRuns() == null ? 0 : po.getSuccessRuns());
        dto.setFailedRuns(po.getFailedRuns() == null ? 0 : po.getFailedRuns());
        dto.setLastRunAt(po.getLastRunAt());
        dto.setCreatedAt(po.getGmtCreated());
        dto.setUpdatedAt(po.getGmtModified());
        return dto;
    }

    private AutomationRunDTO toRunDTO(AutomationRunPO po) {
        AutomationRunDTO dto = new AutomationRunDTO();
        dto.setId(po.getId());
        dto.setTaskId(po.getTaskId());
        dto.setUserId(po.getUserId());
        dto.setStatus(po.getStatus());
        dto.setOutput(po.getOutput());
        dto.setResult(po.getResult());
        dto.setError(po.getError());
        dto.setTriggerType(po.getTriggerType());
        dto.setThreadId(po.getThreadId());
        dto.setAgentId(po.getAgentId());
        dto.setStartedAt(po.getStartedAt());
        dto.setCompletedAt(po.getCompletedAt());
        dto.setDurationMs(po.getDurationMs());
        return dto;
    }
}

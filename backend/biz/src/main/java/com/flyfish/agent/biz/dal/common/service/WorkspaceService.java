package com.flyfish.agent.biz.dal.common.service;

import com.flyfish.agent.biz.dal.common.mapper.WorkspaceMapper;
import com.flyfish.agent.biz.dal.common.model.dto.WorkspaceDTO;
import com.flyfish.agent.biz.dal.common.model.po.WorkspacePO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 工作空间管理服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkspaceService {

    private final WorkspaceMapper workspaceMapper;

    public WorkspaceDTO create(String userId, String name, String path, String icon, String color, String description) {
        LocalDateTime now = LocalDateTime.now();

        WorkspacePO workspace = new WorkspacePO();
        workspace.setId(generateUlid());
        workspace.setUserId(userId);
        workspace.setName(name);
        workspace.setPath(path);
        workspace.setIcon(icon);
        workspace.setColor(color);
        workspace.setDescription(description);
        workspace.setSortOrder(0);
        workspace.setGmtCreated(now);
        workspace.setGmtModified(now);
        workspace.setGmtDeleted(LocalDateTime.of(9999, 12, 31, 23, 59, 59));
        workspace.setIsDeleted(0);

        workspaceMapper.insert(workspace);
        log.info("Workspace created: id={}, name={}, userId={}", workspace.getId(), name, userId);
        return toWorkspaceDTO(workspace);
    }

    public WorkspaceDTO getById(Long id) {
        WorkspacePO po = workspaceMapper.selectById(id);
        return po != null ? toWorkspaceDTO(po) : null;
    }

    public List<WorkspaceDTO> listByUserId(String userId) {
        List<WorkspacePO> poList = workspaceMapper.selectByUserId(userId);
        return poList.stream().map(this::toWorkspaceDTO).toList();
    }

    public WorkspaceDTO update(Long id, String name, String path, String icon, String color, String description, Integer sortOrder) {
        WorkspacePO workspace = workspaceMapper.selectById(id);
        if (workspace == null) {
            throw new RuntimeException("Workspace not found: " + id);
        }

        if (name != null) workspace.setName(name);
        if (path != null) workspace.setPath(path);
        if (icon != null) workspace.setIcon(icon);
        if (color != null) workspace.setColor(color);
        if (description != null) workspace.setDescription(description);
        if (sortOrder != null) workspace.setSortOrder(sortOrder);
        workspace.setGmtModified(LocalDateTime.now());

        workspaceMapper.updateById(workspace);
        return toWorkspaceDTO(workspace);
    }

    public void delete(Long id) {
        workspaceMapper.deleteById(id);
    }

    private WorkspaceDTO toWorkspaceDTO(WorkspacePO po) {
        WorkspaceDTO dto = new WorkspaceDTO();
        dto.setId(po.getId());
        dto.setUserId(po.getUserId());
        dto.setName(po.getName());
        dto.setPath(po.getPath());
        dto.setIcon(po.getIcon());
        dto.setColor(po.getColor());
        dto.setDescription(po.getDescription());
        dto.setSortOrder(po.getSortOrder());
        dto.setGmtCreated(po.getGmtCreated());
        dto.setGmtModified(po.getGmtModified());
        return dto;
    }

    private Long generateUlid() {
        long timestamp = System.currentTimeMillis();
        long random = (long) (Math.random() * 10000);
        return timestamp * 10000 + random;
    }
}

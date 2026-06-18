package com.flyfish.agent.web.controller.mainagent;

import com.flyfish.agent.biz.dal.common.model.dto.WorkspaceDTO;
import com.flyfish.agent.biz.dal.common.service.ChatPersistenceService;
import com.flyfish.agent.biz.dal.common.service.WorkspaceService;
import com.flyfish.agent.infrastructure.context.UserContext;
import com.flyfish.agent.infrastructure.domain.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 工作空间管理 Controller
 *
 * @since 2026-06-11
 */
@RestController
@RequestMapping("/api/ai/workspaces")
@RequiredArgsConstructor
@Tag(name = "工作空间管理", description = "工作空间（项目文件夹）的增删改查")
public class WorkspaceController {

    private final WorkspaceService workspaceService;
    private final ChatPersistenceService chatPersistenceService;

    @GetMapping("/list")
    @Operation(summary = "查询当前用户的工作空间列表")
    public Result<List<WorkspaceDTO>> list() {
        String userId = UserContext.getCurrentUserId();
        List<WorkspaceDTO> workspaces = workspaceService.listByUserId(userId);
        return Result.success(workspaces);
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询工作空间详情")
    public Result<WorkspaceDTO> getById(@PathVariable Long id) {
        WorkspaceDTO workspace = workspaceService.getById(id);
        return Result.success(workspace);
    }

    @PostMapping("/create")
    @Operation(summary = "创建工作空间")
    public Result<WorkspaceDTO> create(@RequestBody Map<String, String> body) {
        String userId = UserContext.getCurrentUserId();
        String name = body.getOrDefault("name", "未命名工作空间");
        String path = body.getOrDefault("path", "");
        String icon = body.getOrDefault("icon", "📁");
        String color = body.getOrDefault("color", "#3B82F6");
        String description = body.getOrDefault("description", "");

        WorkspaceDTO workspace = workspaceService.create(userId, name, path, icon, color, description);
        return Result.success(workspace);
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新工作空间")
    public Result<WorkspaceDTO> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String name = body.get("name") != null ? body.get("name").toString() : null;
        String path = body.get("path") != null ? body.get("path").toString() : null;
        String icon = body.get("icon") != null ? body.get("icon").toString() : null;
        String color = body.get("color") != null ? body.get("color").toString() : null;
        String description = body.get("description") != null ? body.get("description").toString() : null;
        Integer sortOrder = body.get("sortOrder") != null ? Integer.valueOf(body.get("sortOrder").toString()) : null;

        WorkspaceDTO workspace = workspaceService.update(id, name, path, icon, color, description, sortOrder);
        return Result.success(workspace);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除工作空间")
    public Result<Void> delete(@PathVariable Long id) {
        // 级联删除工作空间下的会话和消息
        chatPersistenceService.deleteSessionsByWorkspaceId(id);
        workspaceService.delete(id);
        return Result.success(null);
    }

    /**
     * 将当前用户所有无归属（workspace_id IS NULL）的会话迁移到指定工作空间
     */
    @PostMapping("/{id}/migrate-orphan-conversations")
    @Operation(summary = "将无归属会话迁移到指定工作空间")
    public Result<Map<String, Object>> migrateOrphanConversations(@PathVariable Long id) {
        String userId = UserContext.getCurrentUserId();
        int affected = chatPersistenceService.migrateOrphanConversations(userId, id);
        return Result.success(Map.of("affected", affected));
    }
}

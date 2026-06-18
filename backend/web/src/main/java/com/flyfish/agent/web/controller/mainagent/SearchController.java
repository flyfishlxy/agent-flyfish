package com.flyfish.agent.web.controller.mainagent;

import com.flyfish.agent.biz.dal.common.model.dto.ConversationDTO;
import com.flyfish.agent.biz.dal.common.model.dto.WorkspaceDTO;
import com.flyfish.agent.biz.dal.common.service.ChatPersistenceService;
import com.flyfish.agent.biz.dal.common.service.WorkspaceService;
import com.flyfish.agent.infrastructure.context.UserContext;
import com.flyfish.agent.infrastructure.domain.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 全局搜索 Controller
 *
 * @since 2026-06-11
 */
@RestController
@RequestMapping("/api/ai/search")
@RequiredArgsConstructor
@Tag(name = "全局搜索", description = "搜索对话、工具、技能、自动化")
public class SearchController {

    private final ChatPersistenceService chatPersistenceService;
    private final WorkspaceService workspaceService;

    @GetMapping
    @Operation(summary = "全局搜索")
    public Result<SearchResult> search(
            @RequestParam String keyword,
            @RequestParam(defaultValue = "all") String type) {
        String userId = UserContext.getCurrentUserId();
        SearchResult result = new SearchResult();

        // 搜索对话
        if ("all".equals(type) || "conversation".equals(type)) {
            List<ConversationDTO> conversations = chatPersistenceService.searchConversations(userId, keyword);
            result.setConversations(conversations);
        }

        // 搜索工作空间
        if ("all".equals(type) || "workspace".equals(type)) {
            List<WorkspaceDTO> workspaces = workspaceService.listByUserId(userId);
            // 简单按关键词过滤
            result.setWorkspaces(workspaces.stream()
                    .filter(w -> (w.getName() != null && w.getName().contains(keyword))
                            || (w.getPath() != null && w.getPath().contains(keyword))
                            || (w.getDescription() != null && w.getDescription().contains(keyword)))
                    .toList());
        }

        return Result.success(result);
    }

    @Data
    public static class SearchResult {
        private List<ConversationDTO> conversations;
        private List<WorkspaceDTO> workspaces;
    }
}

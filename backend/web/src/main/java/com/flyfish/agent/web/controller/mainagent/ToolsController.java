package com.flyfish.agent.web.controller.mainagent;

import com.flyfish.agent.agent.SubAgentRegistry;
import com.flyfish.agent.agent.mcp.McpToolkitFactory;
import com.flyfish.agent.infrastructure.domain.Result;
import io.agentscope.core.skill.AgentSkill;
import io.agentscope.core.skill.SkillBox;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 工具管理 Controller，提供子智能体、MCP 工具、自定义技能的查询与管理。
 *
 * 
 * @since 2026-06-11
 */
@RestController
@RequestMapping("/api/ai/tools")
public class ToolsController {

    private static final Logger log = LoggerFactory.getLogger(ToolsController.class);

    private final SubAgentRegistry subAgentRegistry;
    private final McpToolkitFactory mcpToolkitFactory;
    private final SkillBox skillBox;
    private final AgentSkillRepository skillRepository;

    public ToolsController(SubAgentRegistry subAgentRegistry,
                           McpToolkitFactory mcpToolkitFactory,
                           SkillBox skillBox,
                           AgentSkillRepository skillRepository) {
        this.subAgentRegistry = subAgentRegistry;
        this.mcpToolkitFactory = mcpToolkitFactory;
        this.skillBox = skillBox;
        this.skillRepository = skillRepository;
    }

    // ─── VO ─────────────────────────────────────────────────────────

    public record ToolCategory(
            String key,
            String label,
            String description,
            String icon,
            int count
    ) {}

    public record ToolDetail(
            String id,
            String name,
            String description,
            String type,
            String icon,
            String source,
            List<String> tags,
            boolean enabled,
            String content
    ) {}

    public record ToolListResult(
            List<ToolCategory> categories,
            List<ToolDetail> tools
    ) {}

    // ─── API ────────────────────────────────────────────────────────

    /**
     * 查询工具分类及全部工具列表
     */
    @GetMapping(value = "/list", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<ToolListResult> listTools() {
        List<ToolDetail> tools = new ArrayList<>();
        int agentCount = 0, mcpCount = 0, skillCount = 0;

        // 子智能体
        for (SubAgentRegistry.SubAgentInfo agent : subAgentRegistry.list()) {
            tools.add(new ToolDetail(
                    agent.toolName(),
                    agent.name(),
                    agent.description(),
                    "agent",
                    agent.icon(),
                    "内置",
                    agent.expertise(),
                    true,
                    agent.prompt()
            ));
            agentCount++;
        }

        // MCP 工具
        try {
            for (McpToolkitFactory.McpToolInfo toolInfo : mcpToolkitFactory.listTools("mainAgent")) {
                tools.add(new ToolDetail(
                        toolInfo.name(),
                        toolInfo.name(),
                        toolInfo.description(),
                        "mcp",
                        "Wrench",
                        toolInfo.server(),
                        List.of(),
                        true,
                        ""
                ));
                mcpCount++;
            }
        } catch (Exception e) {
            log.warn("Failed to list MCP tools: {}", e.getMessage());
        }

        // 自定义技能
        try {
            for (String skillId : skillBox.getAllSkillIds()) {
                AgentSkill skill = skillBox.getSkill(skillId);
                if (skill != null) {
                    String desc = skill.getDescription() != null ? skill.getDescription() : "";
                    // 截断过长的描述
                    if (desc.length() > 200) {
                        desc = desc.substring(0, 200) + "…";
                    }
                    tools.add(new ToolDetail(
                            skill.getName(),
                            skill.getName(),
                            desc,
                            "skill",
                            "Sparkles",
                            skill.getSource() != null ? skill.getSource() : "MySQL",
                            List.of(),
                            true,
                            skill.getSkillContent() != null ? skill.getSkillContent() : ""
                    ));
                    skillCount++;
                }
            }
        } catch (Exception e) {
            log.warn("Failed to list custom skills: {}", e.getMessage());
        }

        List<ToolCategory> categories = List.of(
                new ToolCategory("agent", "子智能体", "具备特定领域知识的专家智能体，可独立处理专项任务", "Bot", agentCount),
                new ToolCategory("mcp", "MCP 工具", "通过 MCP 协议连接的外部服务工具", "Wrench", mcpCount),
                new ToolCategory("skill", "自定义技能", "基于开放智能体技能标准的可复用工作流", "Sparkles", skillCount)
        );

        return Result.success(new ToolListResult(categories, tools));
    }

    /**
     * 查询单个工具/技能详情
     */
    @GetMapping(value = "/{type}/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Result<ToolDetail> getToolDetail(@PathVariable String type, @PathVariable String id) {
        return switch (type) {
            case "agent" -> subAgentRegistry.list().stream()
                    .filter(a -> a.toolName().equals(id))
                    .findFirst()
                    .map(a -> Result.success(new ToolDetail(
                            a.toolName(), a.name(), a.description(), "agent", a.icon(), "内置",
                            a.expertise(), true, a.prompt()
                    )))
                    .orElse(Result.fail("智能体不存在"));
            case "mcp" -> {
                try {
                    yield mcpToolkitFactory.listTools("mainAgent").stream()
                            .filter(t -> t.name().equals(id))
                            .findFirst()
                            .map(t -> Result.success(new ToolDetail(
                                    t.name(), t.name(), t.description(), "mcp", "Wrench", t.server(),
                                    List.of(), true, ""
                            )))
                            .orElse(Result.fail("MCP 工具不存在"));
                } catch (Exception e) {
                    yield Result.fail("查询 MCP 工具失败: " + e.getMessage());
                }
            }
            case "skill" -> {
                try {
                    AgentSkill skill = skillBox.getSkill(id);
                    if (skill != null) {
                        yield Result.success(new ToolDetail(
                                skill.getName(), skill.getName(), skill.getDescription(), "skill", "Sparkles",
                                skill.getSource() != null ? skill.getSource() : "MySQL",
                                List.of(), true, skill.getSkillContent() != null ? skill.getSkillContent() : ""
                        ));
                    }
                    yield Result.fail("技能不存在");
                } catch (Exception e) {
                    yield Result.fail("查询技能失败: " + e.getMessage());
                }
            }
            default -> Result.fail("不支持的工具类型: " + type);
        };
    }
}

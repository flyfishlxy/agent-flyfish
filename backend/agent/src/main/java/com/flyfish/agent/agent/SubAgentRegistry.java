package com.flyfish.agent.agent;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 子智能体注册表，供前端"召唤专家"列表展示。
 * <p>
 * 每个子智能体 Config 在初始化时将自己注册到此类。
 *
 * 
 * @since 2026-05-20
 */
@Component
public class SubAgentRegistry {

    private final List<SubAgentInfo> agents = Collections.synchronizedList(new ArrayList<>());

    /**
     * 注册一个子智能体（兼容旧调用，展示字段使用默认值）
     *
     * @param name        展示名称
     * @param description 描述
     * @param toolName    主 Agent 调用时的工具名
     */
    public void register(String name, String description, String toolName) {
        agents.add(new SubAgentInfo(name, description, toolName, "Bot", "在线", List.of(), List.of(), ""));
    }

    /**
     * 注册一个子智能体（含完整展示信息）
     *
     * @param name        展示名称
     * @param description 描述
     * @param toolName    主 Agent 调用时的工具名
     * @param icon        图标名称（lucide 图标组件名）
     * @param status      在线状态描述
     * @param expertise   专长标签列表
     * @param skills      关联技能列表
     * @param prompt      推荐提问示例
     */
    public void register(String name, String description, String toolName,
                         String icon, String status,
                         List<String> expertise, List<String> skills, String prompt) {
        agents.add(new SubAgentInfo(name, description, toolName, icon, status, expertise, skills, prompt));
    }

    public List<SubAgentInfo> list() {
        return new ArrayList<>(agents);
    }

    /**
     * 子智能体信息
     */
    public record SubAgentInfo(String name, String description, String toolName,
                               String icon, String status,
                               List<String> expertise, List<String> skills, String prompt) {
    }
}

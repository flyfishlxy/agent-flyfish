package com.flyfish.agent.agent.common.config;

import io.agentscope.core.skill.AgentSkill;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.skill.repository.FileSystemSkillRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Stream;

/**
 * AgentScope Skill 仓库配置。
 *
 * <p>v2 中 SkillBox 已废弃，改用 {@link AgentSkillRepository}。技能按智能体分目录存放：
 * <pre>
 * skills/
 *   mainagent/     → 主智能体技能
 *   healthagent/   → 健管智能体技能
 * </pre>
 * 每个智能体通过 {@link #createForAgent(String)} 加载自己目录下的技能，经 HarnessAgent 的
 * {@code skillRepository(...)} 注册，由 DynamicSkillMiddleware 实现渐进式披露。
 *
 * @since 2026-06-10
 */
@Slf4j
@Component
public class SkillRepositoryConfig {

    @Value("${agentflyfish.skill.local-path:skills}")
    private String localSkillPath;

    /** agentName -> 技能仓库缓存，避免每个 Agent 实例重复建库 */
    private final ConcurrentMap<String, AgentSkillRepository> cache = new ConcurrentHashMap<>();

    /**
     * 按智能体目录名构建其专属技能仓库（skills/{agentName}/），带缓存。
     *
     * @param agentName 智能体目录名，对应 skills/ 下的子目录（如 mainagent / healthagent）
     */
    public AgentSkillRepository createForAgent(String agentName) {
        return cache.computeIfAbsent(agentName, this::doCreate);
    }

    /**
     * 聚合所有智能体目录下的技能，供前端工具/技能列表展示。
     */
    public List<AgentSkill> getAllSkills() {
        List<AgentSkill> result = new ArrayList<>();
        Path root = Path.of(localSkillPath).toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) {
            return result;
        }
        try (Stream<Path> dirs = Files.list(root)) {
            dirs.filter(Files::isDirectory)
                    .sorted()
                    .forEach(agentDir -> {
                        String agentName = agentDir.getFileName().toString();
                        result.addAll(createForAgent(agentName).getAllSkills());
                    });
        } catch (IOException e) {
            log.warn("Failed to list skill agent directories under {}: {}", root, e.getMessage());
        }
        return result;
    }

    /**
     * 按技能名查询单个技能（聚合所有智能体目录）。
     */
    public AgentSkill getSkill(String name) {
        return getAllSkills().stream()
                .filter(s -> name.equals(s.getName()))
                .findFirst()
                .orElse(null);
    }

    private AgentSkillRepository doCreate(String agentName) {
        Path baseDir = resolveSkillDir(agentName);
        FileSystemSkillRepository repo = new FileSystemSkillRepository(baseDir, false);
        log.info("FileSystemSkillRepository for agent={}: path={}, skills={}",
                agentName, baseDir, repo.getAllSkills().size());
        return repo;
    }

    /**
     * 解析技能目录：目录存在则直接使用；不存在则尝试创建，创建失败退回临时目录，
     * 保证应用在技能目录缺失时仍能正常启动。
     */
    private Path resolveSkillDir(String agentName) {
        Path dir = Path.of(localSkillPath, agentName).toAbsolutePath().normalize();
        if (Files.isDirectory(dir)) {
            return dir;
        }
        if (dir.toFile().mkdirs()) {
            log.info("Skill directory created: {}", dir);
            return dir;
        }
        Path fallback = Path.of(System.getProperty("java.io.tmpdir"), "agent-flyfish-skills", agentName);
        fallback.toFile().mkdirs();
        log.warn("Skill directory {} unavailable, falling back to {}", dir, fallback);
        return fallback;
    }
}

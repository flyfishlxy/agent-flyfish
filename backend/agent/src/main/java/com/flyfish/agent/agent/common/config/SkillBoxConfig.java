package com.flyfish.agent.agent.common.config;

import io.agentscope.core.skill.AgentSkill;
import io.agentscope.core.skill.SkillBox;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.skill.repository.FileSystemSkillRepository;
import io.agentscope.core.skill.repository.mysql.MysqlSkillRepository;
import io.agentscope.core.tool.Toolkit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.nio.file.Path;
import java.util.List;

/**
 * AgentScope Skill 配置，集成 MysqlSkillRepository + SkillBox。
 * <p>
 * 启动时从 skills/ 目录读取 SKILL.md 持久化到 MySQL，
 * 再由 SkillBox 注册到 Agent 的 Toolkit 中实现渐进式披露。
 *
 * 
 * @since 2026-06-10
 */
@Slf4j
@Configuration
public class SkillBoxConfig {

    @Value("${agentflyfish.skill.mysql.enabled:true}")
    private boolean mysqlSkillEnabled;

    @Value("${agentflyfish.skill.mysql.database-name:agent_flyfish}")
    private String databaseName;

    @Value("${agentflyfish.skill.mysql.skills-table:agentscope_skills}")
    private String skillsTable;

    @Value("${agentflyfish.skill.mysql.resources-table:agentscope_skill_resources}")
    private String resourcesTable;

    @Value("${agentflyfish.skill.local-path:skills}")
    private String localSkillPath;

    /**
     * MySQL 技能仓库（可读写，自动建表）
     */
    @Bean
    @ConditionalOnProperty(name = "agentflyfish.skill.mysql.enabled", havingValue = "true", matchIfMissing = true)
    public AgentSkillRepository mysqlSkillRepository(DataSource dataSource) {
        MysqlSkillRepository repo = MysqlSkillRepository.builder(dataSource)
                .databaseName(databaseName)
                .skillsTableName(skillsTable)
                .resourcesTableName(resourcesTable)
                .createIfNotExist(true)
                .writeable(true)
                .build();
        log.info("MysqlSkillRepository initialized: db={}, skillsTable={}, resourcesTable={}",
                databaseName, skillsTable, resourcesTable);
        return repo;
    }

    /**
     * SkillBox Bean：先从本地 skills/ 增量导入到 MySQL，再从 MySQL 加载注册到 SkillBox。
     * 保证导入在加载之前，避免读到空表。
     * <p>
     * 增量导入：仅导入 MySQL 中不存在或 skillContent 发生变化的技能，避免每次启动全量重写。
     */
    @Bean
    public SkillBox skillBox(Toolkit sharedToolkit, AgentSkillRepository skillRepository) {
        // 1. 增量导入本地 skills/ 目录（仅写入新增或变更项）
        importLocalSkills(skillRepository, localSkillPath);

        // 2. 从 MySQL 仓库加载技能并注册
        SkillBox skillBox = new SkillBox(sharedToolkit);
        List<AgentSkill> skills = skillRepository.getAllSkills();
        for (AgentSkill skill : skills) {
            skillBox.registerSkill(skill);
            log.info("Skill registered from MySQL: {}", skill.getName());
        }

        // 3. 注册 skill 加载工具，Agent 可通过 load_skill_through_path 按需加载技能内容
        skillBox.registerSkillLoadTool();

        log.info("SkillBox initialized with {} skills", skills.size());
        return skillBox;
    }

    /**
     * 增量导入本地 skills 到 MySQL 仓库。
     * <p>
     * 仅当本地 skill 在 MySQL 中不存在，或 skillContent 与已存版本不一致时才执行 save，
     * 避免每次启动都全量重写（save 的第二个参数 overwrite=true 会清表重写）。
     */
    private void importLocalSkills(AgentSkillRepository repo, String skillPath) {
        Path baseDir = Path.of(skillPath);
        if (!baseDir.toFile().isDirectory()) {
            log.info("Local skill directory not found, skipping import: {}", skillPath);
            return;
        }

        FileSystemSkillRepository fsRepo = new FileSystemSkillRepository(baseDir, false);
        List<AgentSkill> localSkills = fsRepo.getAllSkills();
        if (localSkills.isEmpty()) {
            log.info("No local skills found in {}", skillPath);
            return;
        }

        List<AgentSkill> toImport = new java.util.ArrayList<>();
        for (AgentSkill local : localSkills) {
            String name = local.getName();
            if (!repo.skillExists(name)) {
                toImport.add(local);
                log.info("  - {} : 新增导入", name);
            } else {
                AgentSkill existing = repo.getSkill(name);
                if (existing == null || !java.util.Objects.equals(
                        existing.getSkillContent(), local.getSkillContent())) {
                    toImport.add(local);
                    log.info("  - {} : 内容变更，更新导入", name);
                }
            }
        }

        if (toImport.isEmpty()) {
            log.info("Local skills already up-to-date, skipped import (total {} in {})",
                    localSkills.size(), skillPath);
            return;
        }

        repo.save(toImport, false);
        log.info("Imported {} changed skill(s) from {} into MySQL repository (total local: {})",
                toImport.size(), skillPath, localSkills.size());
        for (AgentSkill skill : toImport) {
            log.info("  - {} : {}", skill.getName(), skill.getDescription());
        }
    }
}

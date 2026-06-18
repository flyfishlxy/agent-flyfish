package com.flyfish.agent.agent.common.config;

import io.agentscope.core.session.Session;
import io.agentscope.core.session.mysql.MysqlSession;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * AgentScope 会话持久化配置。
 *
 * 
 * @since 2026-05-20
 *
 * <p>默认关闭（{@code agentflyfish.session.mysql.enabled=false}）：在 MySQL 不可达的本地
 * 环境下启动时会跳过 Session bean 的装配，{@code AiscopeSessionPersistenceService}
 * 将以 no-op 模式运行；需要持久化记忆时在对应 profile 显式打开开关即可。
 */
@Configuration
public class AgentScopeMemoryConfig {

    @Bean
    @ConditionalOnMissingBean(name = "aiscopeMysqlSession")
    @ConditionalOnProperty(name = "agentflyfish.session.mysql.enabled", havingValue = "true")
    public Session aiscopeMysqlSession(DataSource dataSource) {
        return new MysqlSession(
                dataSource,
                "agent_flyfish",
                "agentscope_sessions",
                true
        );
    }
}

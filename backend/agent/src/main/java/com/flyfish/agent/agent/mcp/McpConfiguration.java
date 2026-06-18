package com.flyfish.agent.agent.mcp;

import com.flyfish.agent.agent.mcp.McpProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(McpProperties.class)
public class McpConfiguration {
}

package com.flyfish.agent.web;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * agent-flyfish启动类
 *
 * 
 * @since 2026-05-20
 */
@SpringBootApplication(scanBasePackages = {"com.flyfish.agent.*"})
@MapperScan(basePackages = "com.flyfish.agent.biz.dal", annotationClass = Mapper.class)
public class AgentFlyfishApplication {
    public static void main(String[] args) {
        SpringApplication.run(AgentFlyfishApplication.class, args);
    }
}

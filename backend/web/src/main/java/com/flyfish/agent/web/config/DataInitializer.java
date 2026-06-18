package com.flyfish.agent.web.config;

import com.flyfish.agent.biz.dal.common.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * 应用启动时初始化默认管理员账号
 *
 * 
 * @since 2026-06-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UserService userService;

    @Override
    public void run(String... args) {
        try {
            userService.initDefaultAdmin();
        } catch (Exception e) {
            log.error("Failed to initialize default admin account: {}", e.getMessage(), e);
        }
    }
}

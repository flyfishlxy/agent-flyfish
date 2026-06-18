package com.flyfish.agent.web.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 应用通用配置下发接口
 * <p>
 * 将当前环境的各类运行时配置通过 API 下发给前端，实现"一次构建，到处运行"。
 *
 * 
 * @since 2026-05-20
 */
@RestController
public class AppConfigController {

    /**
     * 获取应用通用配置（功能开关、运行时参数等）
     */
    @GetMapping("/api/v1/config/app")
    public Map<String, Object> getAppConfig() {
        return Map.of("oauthEnabled", false);
    }
}

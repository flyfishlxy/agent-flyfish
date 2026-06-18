package com.flyfish.agent.web.controller;

import com.flyfish.agent.biz.dal.common.model.dto.UserDTO;
import com.flyfish.agent.biz.dal.common.service.UserService;
import com.flyfish.agent.infrastructure.domain.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 认证控制器：登录、注册、获取当前用户信息
 *
 * @since 2026-06-10
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    /**
     * 用户登录
     */
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        String userId = body.get("userId");
        String password = body.get("password");

        if (userId == null || userId.isBlank() || password == null || password.isBlank()) {
            return Result.fail("400", "账号和密码不能为空");
        }

        try {
            UserDTO user = userService.login(userId, password);
            Map<String, Object> data = Map.of(
                    "token", user.getUserId(),
                    "userId", user.getUserId(),
                    "userName", user.getUserName(),
                    "roleCode", user.getRoleCode() != null ? user.getRoleCode() : "",
                    "orgName", user.getOrgName() != null ? user.getOrgName() : ""
            );
            return Result.success(data);
        } catch (IllegalArgumentException e) {
            return Result.fail("401", e.getMessage());
        }
    }

    /**
     * 用户注册
     */
    @PostMapping("/register")
    public Result<Map<String, Object>> register(@RequestBody Map<String, String> body) {
        String userId = body.get("userId");
        String userName = body.get("userName");
        String password = body.get("password");

        if (userId == null || userId.isBlank() || password == null || password.isBlank()) {
            return Result.fail("400", "账号和密码不能为空");
        }
        if (userName == null || userName.isBlank()) {
            userName = userId;
        }

        try {
            UserDTO user = userService.register(userId, userName, password);
            Map<String, Object> data = Map.of(
                    "token", user.getUserId(),
                    "userId", user.getUserId(),
                    "userName", user.getUserName(),
                    "roleCode", user.getRoleCode() != null ? user.getRoleCode() : "",
                    "orgName", user.getOrgName() != null ? user.getOrgName() : ""
            );
            return Result.success(data);
        } catch (IllegalArgumentException e) {
            return Result.fail("400", e.getMessage());
        }
    }

    /**
     * 获取当前用户信息
     */
    @GetMapping("/me")
    public Result<Map<String, Object>> me(@RequestHeader("X-User-Id") String userId) {
        UserDTO user = userService.getByUserId(userId);
        if (user == null) {
            return Result.fail("404", "用户不存在");
        }
        Map<String, Object> data = Map.of(
                "userId", user.getUserId(),
                "userName", user.getUserName(),
                "roleCode", user.getRoleCode() != null ? user.getRoleCode() : "",
                "orgName", user.getOrgName() != null ? user.getOrgName() : "",
                "loginId", user.getLoginId() != null ? user.getLoginId() : ""
        );
        return Result.success(data);
    }
}

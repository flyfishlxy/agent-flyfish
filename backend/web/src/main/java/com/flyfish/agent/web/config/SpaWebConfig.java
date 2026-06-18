package com.flyfish.agent.web.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * SPA 路由回退控制器。
 * 将非 API、非静态资源的路径转发到 index.html，由前端路由处理。
 * <p>
 * Spring MVC 优先匹配 @RestController 的精确路径，未匹配的才会落到此控制器。
 * 正则 [^\\.]* 排除带文件扩展名的请求（如 .css、.js、.svg），确保静态资源正常加载。
 * <p>
 * <b>设计约束</b>：所有后端 REST 接口必须使用 {@code /api} 路径前缀（如 /api/v1/tasks、
 * /api/ai/agui），确保被 @RestController 精确匹配而非被此通配符控制器捕获。
 * 若新增后端接口未加 /api 前缀，其路径会被本控制器匹配并转发到 index.html，
 * 导致接口返回 HTML 而非 JSON。
 *
 * 
 * @since 2026-05-20
 */
@Controller
public class SpaWebConfig {

    @GetMapping(value = {
            "/",
            "/{path1:[^\\.]*}",
            "/{path1}/{path2:[^\\.]*}",
            "/{path1}/{path2}/{path3:[^\\.]*}",
            "/{path1}/{path2}/{path3}/{path4:[^\\.]*}",
            "/{path1}/{path2}/{path3}/{path4}/{path5:[^\\.]*}"
    })
    public String forward() {
        return "forward:/index.html";
    }
}

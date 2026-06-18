package com.flyfish.agent.web.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flyfish.agent.infrastructure.context.UserContext;
import com.flyfish.agent.infrastructure.domain.Result;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 用户上下文拦截器。
 * <p>从请求头读取用户标识并注入 ThreadLocal，缺失时返回 401 阻止请求继续处理。</p>
 * <p>支持两种方式传递用户标识：</p>
 * <ol>
 *   <li>{@code X-User-Id} 请求头（前端直接传递 userId）</li>
 *   <li>{@code Authorization} 请求头，格式 {@code Bearer <token>}（token 即 userId）</li>
 * </ol>
 */
@Component
public class UserContextInterceptor implements HandlerInterceptor {

    private static final String HEADER_X_USER_ID = "X-User-Id";
    private static final String HEADER_AUTHORIZATION = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String CONTENT_TYPE_JSON = "application/json;charset=UTF-8";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public boolean preHandle(HttpServletRequest request,
                              HttpServletResponse response,
                              Object handler) throws Exception {
        // 优先从 X-User-Id 获取
        String userId = request.getHeader(HEADER_X_USER_ID);

        // 回退从 Authorization: Bearer <token> 获取
        if (userId == null || userId.isBlank()) {
            String authHeader = request.getHeader(HEADER_AUTHORIZATION);
            if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
                userId = authHeader.substring(BEARER_PREFIX.length()).trim();
            }
        }

        // 无用户标识 → 直接拦截，返回 401
        if (userId == null || userId.isBlank()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(CONTENT_TYPE_JSON);
            Result<Void> errorResult = Result.fail("401", "用户未登录");
            response.getWriter().write(objectMapper.writeValueAsString(errorResult));
            return false;
        }

        UserContext.setCurrentUserId(userId.trim());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request,
                                 HttpServletResponse response,
                                 Object handler, Exception ex) {
        // 无条件清理，防止线程池复用泄漏
        UserContext.clear();
    }
}

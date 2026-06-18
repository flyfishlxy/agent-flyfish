package com.flyfish.agent.infrastructure.context;

/**
 * 全局用户上下文，基于 {@link ThreadLocal} 存储当前请求的用户标识（openId）。
 *
 * <p>生命周期：</p>
 * <ul>
 *   <li>注入：由 {@code UserContextInterceptor} 在请求处理前从 {@code X-User-Id} 请求头读取并设置</li>
 *   <li>读取：Service 层通过 {@link #getCurrentUserId()} 获取当前用户标识</li>
 *   <li>清理：由 {@code UserContextInterceptor} 在 {@code afterCompletion} 中无条件清除</li>
 * </ul>
 *
 * <p>使用示例：</p>
 * <pre>{@code
 * String userId = UserContext.getCurrentUserId();
 * if (!UserContext.hasContext()) {
 *     throw new ServiceException(ErrorCode.USER_UNAUTHORIZED);
 * }
 * }</pre>
 *
 * 
 * @since 2026-05-20
 */
public final class UserContext {

    private static final ThreadLocal<String> CURRENT_USER_ID = new ThreadLocal<>();

    private UserContext() {
        // 工具类禁止实例化
    }

    /**
     * 设置当前用户 ID。
     * <p>由拦截器在请求开始时调用。</p>
     *
     * @param openId 当前用户的 openId 标识
     */
    public static void setCurrentUserId(String openId) {
        CURRENT_USER_ID.set(openId);
    }

    /**
     * 获取当前用户 ID。
     * <p>Service 层调用此方法获取当前请求对应的用户标识。</p>
     *
     * @return 当前用户的 openId，未设置时返回 {@code null}
     */
    public static String getCurrentUserId() {
        return CURRENT_USER_ID.get();
    }

    /**
     * 判断是否已设置用户上下文。
     *
     * @return 已设置返回 {@code true}，否则 {@code false}
     */
    public static boolean hasContext() {
        return CURRENT_USER_ID.get() != null;
    }

    /**
     * 清理当前用户上下文。
     * <p>由拦截器在请求结束后无条件调用，防止线程池复用时泄漏到其他请求。</p>
     */
    public static void clear() {
        CURRENT_USER_ID.remove();
    }
}

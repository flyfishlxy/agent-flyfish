package com.flyfish.agent.agent.common.longterm.core;

import java.util.Optional;

/**
 * 长期记忆请求线程上下文持有器。
 */
public final class MemoryRequestContextHolder {

    private static final ThreadLocal<MemoryRequestContext> CONTEXT = new ThreadLocal<>();

    private MemoryRequestContextHolder() {
    }

    public static void set(MemoryRequestContext context) {
        if (context == null) {
            CONTEXT.remove();
            return;
        }
        CONTEXT.set(context);
    }

    public static Optional<MemoryRequestContext> get() {
        return Optional.ofNullable(CONTEXT.get());
    }

    public static void clear() {
        CONTEXT.remove();
    }
}

/*
 * Copyright (c) 2025 FlyfishX Contributors. All rights reserved.
 * Licensed under the Apache License, Version 2.0.
 */
package com.flyfish.agent.infrastructure.util;

import com.flyfish.agent.infrastructure.exception.AgentFlyfishExceptionCode;
import io.micrometer.common.util.StringUtils;
import org.springframework.util.CollectionUtils;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * 参数校验断言
 *
 * 
 * @version V1.0
 * @since 2026-05-20
 */
public class AssertUtils {

    private static final String DEFAULT_EXCEPTION_MESSAGE = "参数不能为空";

    /**
     * 校验为true
     *
     * @param var
     */
    public static void isTrue(Boolean var) {
        if (var == null) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(DEFAULT_EXCEPTION_MESSAGE);
        }
        if (!var) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure("参数不能为false");
        }
    }

    public static void isTrue(Boolean var, String exceptionMessage) {
        if (var == null) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(DEFAULT_EXCEPTION_MESSAGE);
        }
        if (!var) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(StringUtils.isBlank(exceptionMessage) ? "参数不能为false" : exceptionMessage);
        }
    }

    public static void equals(Object a, Object b) {
        if (!Objects.equals(a, b)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure("参数对象不相等");
        }
    }

    public static void equals(Object a, Object b, String message) {
        if (!Objects.equals(a, b)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(message);
        }
    }
    /**
     * 校验字符串非空
     *
     * @param var
     */
    public static void hasText(String var) {
        if (StringUtils.isBlank(var)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(DEFAULT_EXCEPTION_MESSAGE);
        }
    }

    public static void hasText(String var, String exceptionMessage) {
        if (StringUtils.isBlank(var)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(exceptionMessage);
        }
    }

    public static void hasText(String... vars) {
        for (String var : vars) {
            if (StringUtils.isBlank(var)) {
                throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(DEFAULT_EXCEPTION_MESSAGE);
            }
        }
    }

    public static void hasText(Supplier<String> message, String... vars) {
        for (String var : vars) {
            if (StringUtils.isBlank(var)) {
                throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(message.get());
            }
        }
    }

    /**
     * 校验对象非空
     *
     * @param var
     * @param exceptionMessage
     */
    public static void notBlank(String var, String exceptionMessage) {
        if (StringUtils.isBlank(var)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(exceptionMessage);
        }

    }

    public static void notBlank(String var) {
        if (StringUtils.isBlank(var)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(DEFAULT_EXCEPTION_MESSAGE);
        }
    }

    /**
     * 校验对象非空
     *
     * @param var
     * @param exceptionMessage
     */
    public static void notNull(Object var, String exceptionMessage) {
        if (null == var) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(exceptionMessage);
        }

    }

    public static void notNull(Object var) {
        if (null == var) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(DEFAULT_EXCEPTION_MESSAGE);
        }
    }

    /**
     * 校验集合非空
     *
     * @param var
     */
    public static void notEmpty(Collection var) {
        if (CollectionUtils.isEmpty(var)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(DEFAULT_EXCEPTION_MESSAGE);
        }
    }

    public static void notEmpty(Collection var, String exceptionMessage) {
        if (CollectionUtils.isEmpty(var)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(exceptionMessage);
        }
    }


    /**
     * 校验包含：不包含则报错
     *
     * @param textToSearch
     * @param substring
     * @param message
     */
    public static void isContain(String textToSearch, String substring, String message) {
        if (StringUtils.isEmpty(textToSearch)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(DEFAULT_EXCEPTION_MESSAGE);
        }
        if (StringUtils.isEmpty(substring)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(DEFAULT_EXCEPTION_MESSAGE);
        }
        if (textToSearch.contains(substring)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(message);
        }
    }

    public static <T> void isContain(T t, List<T> list, String message) {
        if (Objects.isNull(t) || CollectionUtils.isEmpty(list) || !list.contains(t)) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(StringUtils.isBlank(message) ? "参数校验失败" : message);
        }
    }

    /**
     * 正则表达式校验
     *
     * @param var
     * @param regex
     * @see RegexUtils
     */
    public static void match(CharSequence var, String regex) {
        boolean isMatch = Pattern.matches(regex, var);
        if (!isMatch) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(DEFAULT_EXCEPTION_MESSAGE);
        }
    }

    public static void match(CharSequence var, String regex, String exceptionMessage) {
        boolean isMatch = Pattern.matches(regex, var);
        if (!isMatch) {
            throw AgentFlyfishExceptionCode.INVALID_ARGS.failure(exceptionMessage);
        }
    }
}

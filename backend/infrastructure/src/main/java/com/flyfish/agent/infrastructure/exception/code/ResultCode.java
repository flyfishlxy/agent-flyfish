package com.flyfish.agent.infrastructure.exception.code;

/**
 * 错误码基础接口，定义错误码前缀常量
 *
 * 
 * @since 2026-05-20
 */
public interface ResultCode {
    String SYS = "SYS";
    String COMMON = "C";
    String AUTH = "AUTH";

    String code();

    String message();
}
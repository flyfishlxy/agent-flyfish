package com.flyfish.agent.infrastructure.exception;

import com.flyfish.agent.infrastructure.exception.code.ServiceCode;

/**
 * 异常码定义，除非外部应用需要知道特定的异常发生了，否则不要轻易定义新的异常码
 *
 * 
 * @since 2026-05-20
 */
public enum AgentFlyfishExceptionCode implements ServiceCode {

    /**
     * 异常编码定义
     */
    INVALID_ARGS("1", "参数无效"),
    COMMON_BIZ_EXP("2", "业务异常"),
    USER_UNAUTHORIZED("401","无权限操作"),
    EXTERNAL_BIZ_EXP("500","外部系统接口调用异常"),


    ;

    private final String code;
    private final String message;

    AgentFlyfishExceptionCode(String code, String message) {
        this.code = code;
        this.message = message;
    }

    @Override
    public String code() {
        return this.code;
    }

    @Override
    public String message() {
        return this.message;
    }

    public ServiceException failure(String msg) {
        return new ServiceException(this.code,msg);
    }
}

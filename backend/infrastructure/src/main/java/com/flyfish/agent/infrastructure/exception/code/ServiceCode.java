package com.flyfish.agent.infrastructure.exception.code;


import com.flyfish.agent.infrastructure.exception.ServiceException;

/**
 * 业务错误码接口，提供快速创建 ServiceException 的便捷方法
 *
 * 
 * @since 2026-05-20
 */
public interface ServiceCode extends ResultCode{
    default ServiceException failure() {
        return new ServiceException(this);
    }

    default ServiceException failure(Throwable cause) {
        return new ServiceException(this, cause);
    }
}

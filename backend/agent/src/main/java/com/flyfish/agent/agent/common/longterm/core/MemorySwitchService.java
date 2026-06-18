package com.flyfish.agent.agent.common.longterm.core;

import org.springframework.stereotype.Service;

/**
 * 长期记忆动态开关服务。
 *
 * <p>MVP 版本使用配置文件控制开关，后续可接入系统字典等配置中心。
 *
 * 
 * @since 2026-05-20
 */
@Service
public class MemorySwitchService {

    /**
     * 查询 retrieve 开关是否开启。
     * MVP 版本默认开启，后续可接入配置中心。
     *
     * @return true=开启，false=关闭
     */
    public boolean isRetrieveEnabled() {
        return true;
    }

    /**
     * 查询 record 开关是否开启。
     * MVP 版本默认开启，后续可接入配置中心。
     *
     * @return true=开启，false=关闭
     */
    public boolean isRecordEnabled() {
        return true;
    }
}

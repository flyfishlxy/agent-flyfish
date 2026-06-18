package com.flyfish.agent.biz.dal.common.model.po;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户表(platform_user)实体类
 *
 * 
 * @since 2026-06-10
 */
@Data
public class UserPO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 物理主键 */
    private Long pkId;

    /** 业务主键（ULID） */
    private Long id;

    /** 用户ID（登录账号） */
    private String userId;

    /** 用户姓名 */
    private String userName;

    /** 登录密码（BCrypt 加密） */
    private String password;

    /** 登录id（手机号） */
    private String loginId;

    /** 角色编码: leader/auditor/reporter */
    private String roleCode;

    /** 机构ID */
    private Long orgId;

    /** 机构名称 */
    private String orgName;

    /** 状态: 0-停用 1-启用 */
    private Integer status;

    /** 最后登录时间 */
    private LocalDateTime lastLoginAt;

    /** 创建时间 */
    private LocalDateTime gmtCreated;

    /** 更新时间 */
    private LocalDateTime gmtModified;

    /** 逻辑删除时间 */
    private LocalDateTime gmtDeleted;

    /** 1=已删除 0=未删除 */
    private Integer isDeleted;
}

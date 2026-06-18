package com.flyfish.agent.biz.dal.common.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户 DTO
 * <p>
 * Controller 返回此对象而非 UserPO，避免暴露 password 等敏感字段。
 */
@Data
public class UserDTO {

    private Long id;

    private String userId;

    private String userName;

    private String loginId;

    private String roleCode;

    private String orgName;

    private Integer status;

    private LocalDateTime lastLoginAt;

    private LocalDateTime gmtCreated;
}

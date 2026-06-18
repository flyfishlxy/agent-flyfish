package com.flyfish.agent.biz.dal.common.model.po;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 工作空间表(platform_workspace)实体类
 *
 * 
 * @since 2026-06-11
 */
@Data
public class WorkspacePO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 物理主键 */
    private Long pkId;

    /** 业务主键（ULID） */
    private Long id;

    /** 所属用户ID */
    private String userId;

    /** 工作空间名称 */
    private String name;

    /** 工作空间路径/描述 */
    private String path;

    /** 图标（emoji 或图标名） */
    private String icon;

    /** 颜色标识 */
    private String color;

    /** 描述 */
    private String description;

    /** 排序权重 */
    private Integer sortOrder;

    /** 创建时间 */
    private LocalDateTime gmtCreated;

    /** 更新时间 */
    private LocalDateTime gmtModified;

    /** 逻辑删除时间 */
    private LocalDateTime gmtDeleted;

    /** 1=已删除 0=未删除 */
    private Integer isDeleted;
}

package com.flyfish.agent.biz.dal.common.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作空间 DTO
 * <p>
 * Controller 返回此对象而非 WorkspacePO，避免暴露数据库内部字段（pkId、gmtDeleted、isDeleted 等）。
 */
@Data
public class WorkspaceDTO {

    private Long id;

    private String userId;

    private String name;

    private String path;

    private String icon;

    private String color;

    private String description;

    private Integer sortOrder;

    private LocalDateTime gmtCreated;

    private LocalDateTime gmtModified;
}

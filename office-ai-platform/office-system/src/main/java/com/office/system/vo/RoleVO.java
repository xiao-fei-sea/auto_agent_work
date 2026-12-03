package com.office.system.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 角色列表项响应（GET /api/role/page）。
 */
@Data
public class RoleVO {

    private Long id;

    private String roleName;

    private String roleCode;

    private String description;

    private LocalDateTime createTime;
}

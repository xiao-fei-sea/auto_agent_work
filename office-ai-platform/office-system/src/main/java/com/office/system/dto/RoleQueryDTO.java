package com.office.system.dto;

import lombok.Data;

/**
 * 角色分页查询参数（GET /api/role/page）。
 */
@Data
public class RoleQueryDTO {

    private Long pageNum = 1L;

    private Long pageSize = 10L;

    private String roleName;

    private String roleCode;
}

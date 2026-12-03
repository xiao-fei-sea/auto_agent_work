package com.office.system.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.Data;

/**
 * 角色新增/修改请求参数（POST /api/role/create、PUT /api/role/update）。
 */
@Data
public class RoleDTO {

    /** 修改时必填 */
    private Long id;

    @NotBlank(message = "角色名称不能为空")
    @Size(max = 50, message = "角色名称最长 50 字")
    private String roleName;

    @NotBlank(message = "角色编码不能为空")
    @Pattern(regexp = "^[A-Z][A-Z0-9_]{2,49}$", message = "角色编码需为 3-50 位大写字母、数字或下划线")
    private String roleCode;

    @Size(max = 255, message = "描述最长 255 字")
    private String description;

    /** 权限点 ID 集合，null 表示不调整 */
    private List<Long> permissionIds;
}

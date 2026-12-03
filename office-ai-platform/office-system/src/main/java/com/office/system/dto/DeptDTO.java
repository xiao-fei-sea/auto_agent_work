package com.office.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import lombok.Data;

/**
 * 部门新增/修改请求参数（POST /api/dept/create、PUT /api/dept/update）。
 */
@Data
public class DeptDTO {

    /** 修改时必填 */
    private Long id;

    @NotBlank(message = "部门名称不能为空")
    @Size(max = 100, message = "部门名称最长 100 字")
    private String deptName;

    /** 上级部门，0 或空表示根部门 */
    private Long parentId;

    private Long leaderId;

    /** 状态：0 禁用 1 启用，新增缺省为 1 */
    private Integer status;
}

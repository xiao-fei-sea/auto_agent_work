package com.office.system.vo;

import java.util.ArrayList;
import java.util.List;

import lombok.Data;

/**
 * 权限点树节点响应（GET /api/role/permission-tree）。
 */
@Data
public class PermissionTreeVO {

    private Long id;

    private String permissionName;

    private String permissionCode;

    private Long parentId;

    /** 类型：0 目录 1 菜单 2 按钮 */
    private Integer permissionType;

    private List<PermissionTreeVO> children = new ArrayList<>();
}

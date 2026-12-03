package com.office.system.service;

import java.util.List;

import com.office.common.result.PageResult;
import com.office.system.dto.RoleDTO;
import com.office.system.dto.RoleQueryDTO;
import com.office.system.vo.PermissionTreeVO;
import com.office.system.vo.RoleVO;

/**
 * 角色权限服务（W2.1.6）。
 */
public interface SysRoleService {

    /**
     * 角色分页查询。
     */
    PageResult<RoleVO> page(RoleQueryDTO query);

    /**
     * 新增角色：编码唯一；permissionIds 非空则同时授权。
     */
    void create(RoleDTO dto);

    /**
     * 修改角色：编码唯一；permissionIds 非空则重建授权。
     */
    void update(RoleDTO dto);

    /**
     * 删除角色（逻辑删除）：已分配给用户或为内置超级管理员角色时拒绝。
     */
    void delete(Long roleId);

    /**
     * 全量权限点树（供授权勾选）。
     */
    List<PermissionTreeVO> permissionTree();

    /**
     * 查询角色已授权的权限点 ID（GET /api/role/{roleId}/menus）。
     */
    List<Long> permissionIdsOf(Long roleId);

    /**
     * 分配权限点（PUT /api/role/{roleId}/menus）：全量覆盖。
     */
    void assignPermissions(Long roleId, List<Long> permissionIds);
}

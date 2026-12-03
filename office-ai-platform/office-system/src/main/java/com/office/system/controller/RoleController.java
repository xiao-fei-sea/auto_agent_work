package com.office.system.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.office.common.result.PageResult;
import com.office.common.result.Result;
import com.office.system.dto.RoleDTO;
import com.office.system.dto.RoleQueryDTO;
import com.office.system.service.SysRoleService;
import com.office.system.vo.PermissionTreeVO;
import com.office.system.vo.RoleVO;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * 角色权限管理接口（W2.1.6）。
 */
@Tag(name = "角色权限")
@RestController
@RequestMapping("/api/role")
public class RoleController {

    @Resource
    private SysRoleService roleService;

    @Operation(summary = "角色分页查询", description = "需 role:list")
    @GetMapping("/page")
    @PreAuthorize("hasPermission('role:list')")
    public Result<PageResult<RoleVO>> page(RoleQueryDTO query) {
        return Result.success(roleService.page(query));
    }

    @Operation(summary = "新增角色", description = "角色编码唯一；需 role:create")
    @PostMapping("/create")
    @PreAuthorize("hasPermission('role:create')")
    public Result<Void> create(@RequestBody @Valid RoleDTO dto) {
        roleService.create(dto);
        return Result.success("新增成功", null);
    }

    @Operation(summary = "修改角色", description = "需 role:update")
    @PutMapping("/update")
    @PreAuthorize("hasPermission('role:update')")
    public Result<Void> update(@RequestBody @Valid RoleDTO dto) {
        roleService.update(dto);
        return Result.success("修改成功", null);
    }

    @Operation(summary = "删除角色", description = "已分配用户或超管角色拒绝删除；需 role:update")
    @DeleteMapping("/delete")
    @PreAuthorize("hasPermission('role:update')")
    public Result<Void> delete(@RequestParam Long roleId) {
        roleService.delete(roleId);
        return Result.success("删除成功", null);
    }

    @Operation(summary = "权限点树", description = "全量权限点树，供授权勾选；需 role:list")
    @GetMapping("/permission-tree")
    @PreAuthorize("hasPermission('role:list')")
    public Result<List<PermissionTreeVO>> permissionTree() {
        return Result.success(roleService.permissionTree());
    }

    @Operation(summary = "查询角色权限点", description = "返回角色已授权的权限点 ID 集合；需 role:list")
    @GetMapping("/{roleId}/menus")
    @PreAuthorize("hasPermission('role:list')")
    public Result<List<Long>> permissionIds(@PathVariable Long roleId) {
        return Result.success(roleService.permissionIdsOf(roleId));
    }

    @Operation(summary = "分配权限点", description = "全量覆盖角色权限，变更即时影响接口访问；需 role:assign")
    @PutMapping("/{roleId}/menus")
    @PreAuthorize("hasPermission('role:assign')")
    public Result<Void> assignPermissions(@PathVariable Long roleId, @RequestBody List<Long> permissionIds) {
        roleService.assignPermissions(roleId, permissionIds);
        return Result.success("授权成功", null);
    }
}

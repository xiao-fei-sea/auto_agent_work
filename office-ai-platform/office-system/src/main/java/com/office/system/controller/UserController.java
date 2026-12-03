package com.office.system.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.office.common.result.PageResult;
import com.office.common.result.Result;
import com.office.system.dto.UserDTO;
import com.office.system.dto.UserQueryDTO;
import com.office.system.service.SysUserService;
import com.office.system.vo.UserInfoVO;
import com.office.system.vo.UserVO;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * 用户接口：当前用户信息（W1.3.4）+ 用户管理（W2.1.3）。
 */
@Tag(name = "用户管理")
@RestController
@RequestMapping("/api/user")
public class UserController {

    @Resource
    private SysUserService sysUserService;

    @Operation(summary = "获取当前用户信息", description = "返回用户、部门、角色与权限点集合")
    @GetMapping("/info")
    public Result<UserInfoVO> info() {
        return Result.success(sysUserService.getUserInfo());
    }

    @Operation(summary = "用户分页查询", description = "支持用户名/姓名模糊、部门、状态筛选；需 user:list")
    @GetMapping("/page")
    @PreAuthorize("hasPermission('user:list')")
    public Result<PageResult<UserVO>> page(UserQueryDTO query) {
        return Result.success(sysUserService.page(query));
    }

    @Operation(summary = "新增用户", description = "密码 BCrypt 加密，角色绑定；需 user:create")
    @PostMapping("/create")
    @PreAuthorize("hasPermission('user:create')")
    public Result<Void> create(@RequestBody @Valid UserDTO dto) {
        sysUserService.create(dto);
        return Result.success("新增成功", null);
    }

    @Operation(summary = "修改用户", description = "密码留空不改；需 user:update")
    @PutMapping("/update")
    @PreAuthorize("hasPermission('user:update')")
    public Result<Void> update(@RequestBody @Valid UserDTO dto) {
        sysUserService.update(dto);
        return Result.success("修改成功", null);
    }

    @Operation(summary = "删除用户", description = "逻辑删除，禁止删除当前账号与超级管理员；需 user:delete")
    @DeleteMapping("/delete")
    @PreAuthorize("hasPermission('user:delete')")
    public Result<Void> delete(@RequestParam Long id) {
        sysUserService.delete(id);
        return Result.success("删除成功", null);
    }
}

package com.office.system.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.office.common.result.Result;
import com.office.system.service.SysUserService;
import com.office.system.vo.UserInfoVO;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;

/**
 * 当前用户接口（W1.3.4）：GET /api/user/info，需携带 Authorization。
 */
@Tag(name = "当前用户")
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
}

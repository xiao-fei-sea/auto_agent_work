package com.office.system.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.office.common.result.Result;
import com.office.system.dto.LoginDTO;
import com.office.system.dto.RegisterDTO;
import com.office.system.service.AuthService;
import com.office.system.vo.LoginVO;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * 认证接口（W1.3.2）：POST /api/auth/login、POST /api/auth/register，均匿名访问。
 */
@Tag(name = "认证")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Resource
    private AuthService authService;

    @Operation(summary = "登录", description = "用户名密码登录，成功签发 JWT；失败返回 1001")
    @PostMapping("/login")
    public Result<LoginVO> login(@RequestBody @Valid LoginDTO dto) {
        return Result.success(authService.login(dto));
    }

    @Operation(summary = "注册", description = "创建账号（默认 EMPLOYEE 角色），成功自动登录签发 JWT；用户名重复返回 1002")
    @PostMapping("/register")
    public Result<LoginVO> register(@RequestBody @Valid RegisterDTO dto) {
        return Result.success(authService.register(dto));
    }
}

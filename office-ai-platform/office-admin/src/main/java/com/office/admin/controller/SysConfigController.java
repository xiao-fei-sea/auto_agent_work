package com.office.admin.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.office.admin.service.SysConfigService;
import com.office.admin.vo.SysConfigVO;
import com.office.common.result.Result;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;

/**
 * 系统配置接口（接口设计 §9）。
 *
 * <p>{@code config:list} 权限校验同时作为 M1「无权限用户返回 403」验收载体。</p>
 */
@Tag(name = "系统配置")
@RestController
@RequestMapping("/api/admin/config")
public class SysConfigController {

    @Resource
    private SysConfigService sysConfigService;

    @Operation(summary = "系统配置列表", description = "需 config:list 权限")
    @GetMapping("/list")
    @PreAuthorize("hasPermission('config:list')")
    public Result<List<SysConfigVO>> list() {
        return Result.success(sysConfigService.listAll());
    }
}

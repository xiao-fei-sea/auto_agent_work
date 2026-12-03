package com.office.admin.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.office.admin.dto.OperationLogQueryDTO;
import com.office.admin.service.OperationLogService;
import com.office.admin.vo.OperationLogVO;
import com.office.common.result.PageResult;
import com.office.common.result.Result;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;

/**
 * 操作日志查询接口（W7.1.4）。
 */
@Tag(name = "操作日志")
@RestController
@RequestMapping("/api/admin/log")
public class OperationLogController {

    @Resource
    private OperationLogService operationLogService;

    @Operation(summary = "操作日志分页", description = "按模块、操作人、状态、时间范围筛选；需 log:list")
    @GetMapping("/page")
    @PreAuthorize("hasPermission('log:list')")
    public Result<PageResult<OperationLogVO>> page(OperationLogQueryDTO query) {
        return Result.success(operationLogService.page(query));
    }
}

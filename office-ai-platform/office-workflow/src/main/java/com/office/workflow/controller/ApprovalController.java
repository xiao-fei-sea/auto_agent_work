package com.office.workflow.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.office.common.result.PageResult;
import com.office.common.result.Result;
import com.office.workflow.dto.ApprovalHandleDTO;
import com.office.workflow.dto.ApprovalSubmitDTO;
import com.office.workflow.service.ApprovalService;
import com.office.workflow.vo.ApprovalVO;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * 审批接口（W6.1.3）。
 *
 * <p>审批人只能是真实用户；AI 工具仅可调用提交与查询，不提供机器人审批入口。</p>
 */
@Tag(name = "审批管理")
@RestController
@RequestMapping("/api/approval")
public class ApprovalController {

    @Resource
    private ApprovalService approvalService;

    @Operation(summary = "提交审批申请", description = "启动 Flowable 流程，审批人默认取申请人部门负责人")
    @PostMapping("/submit")
    @PreAuthorize("hasPermission('approval:submit')")
    public Result<ApprovalVO> submit(@RequestBody @Valid ApprovalSubmitDTO dto) {
        return Result.success("提交成功", approvalService.submit(dto));
    }

    @Operation(summary = "我的申请分页")
    @GetMapping("/my")
    @PreAuthorize("hasPermission('approval:list')")
    public Result<PageResult<ApprovalVO>> my(@RequestParam(defaultValue = "1") long pageNum,
                                             @RequestParam(defaultValue = "10") long pageSize,
                                             @RequestParam(required = false) String status) {
        return Result.success(approvalService.my(pageNum, pageSize, status));
    }

    @Operation(summary = "待我审批分页")
    @GetMapping("/todo")
    @PreAuthorize("hasPermission('approval:todo')")
    public Result<PageResult<ApprovalVO>> todo(@RequestParam(defaultValue = "1") long pageNum,
                                               @RequestParam(defaultValue = "10") long pageSize) {
        return Result.success(approvalService.todo(pageNum, pageSize));
    }

    @Operation(summary = "我已处理的审批分页")
    @GetMapping("/done")
    @PreAuthorize("hasPermission('approval:list')")
    public Result<PageResult<ApprovalVO>> done(@RequestParam(defaultValue = "1") long pageNum,
                                               @RequestParam(defaultValue = "10") long pageSize) {
        return Result.success(approvalService.done(pageNum, pageSize));
    }

    @Operation(summary = "审批详情")
    @GetMapping("/{id}")
    @PreAuthorize("hasPermission('approval:list')")
    public Result<ApprovalVO> detail(@PathVariable Long id) {
        return Result.success(approvalService.detail(id));
    }

    @Operation(summary = "审批通过", description = "仅当前审批人可操作")
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasPermission('approval:handle')")
    public Result<ApprovalVO> approve(@PathVariable Long id,
                                      @RequestBody(required = false) @Valid ApprovalHandleDTO dto) {
        return Result.success("审批通过", approvalService.approve(id, dto));
    }

    @Operation(summary = "审批驳回", description = "仅当前审批人可操作")
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasPermission('approval:handle')")
    public Result<ApprovalVO> reject(@PathVariable Long id,
                                     @RequestBody(required = false) @Valid ApprovalHandleDTO dto) {
        return Result.success("已驳回", approvalService.reject(id, dto));
    }
}

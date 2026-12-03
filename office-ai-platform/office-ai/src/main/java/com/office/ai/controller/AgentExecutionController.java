package com.office.ai.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.office.ai.dto.ExecuteDTO;
import com.office.ai.dto.ExecutionQueryDTO;
import com.office.ai.service.AgentExecutionService;
import com.office.ai.vo.ExecutionDetailVO;
import com.office.ai.vo.ExecutionItemVO;
import com.office.ai.vo.ExecutionSubmitVO;
import com.office.common.result.PageResult;
import com.office.common.result.Result;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * Agent 执行接口（W4.4.3 / W4.4.4）。
 */
@Tag(name = "AI 任务执行")
@RestController
@RequestMapping("/api/agent")
public class AgentExecutionController {

    @Resource
    private AgentExecutionService executionService;

    @Operation(summary = "提交任务并同步执行",
            description = "Planner 拆解需求后按 DAG 调度多 Agent 执行，返回执行编号与最终状态")
    @PostMapping("/execute")
    @PreAuthorize("hasPermission('agent:execute')")
    public Result<ExecutionSubmitVO> execute(@RequestBody @Valid ExecuteDTO dto) {
        return Result.success("执行完成", executionService.submit(dto));
    }

    @Operation(summary = "执行详情", description = "含执行概况、计划目标、各步骤状态与工具调用明细")
    @GetMapping("/execution/{id}")
    @PreAuthorize("hasPermission('agent:execute')")
    public Result<ExecutionDetailVO> detail(@PathVariable Long id) {
        return Result.success(executionService.detail(id));
    }

    @Operation(summary = "执行历史分页", description = "仅返回当前登录用户发起的执行记录，按创建时间倒序")
    @GetMapping("/execution/page")
    @PreAuthorize("hasPermission('agent:execute')")
    public Result<PageResult<ExecutionItemVO>> page(ExecutionQueryDTO query) {
        return Result.success(executionService.page(query));
    }
}

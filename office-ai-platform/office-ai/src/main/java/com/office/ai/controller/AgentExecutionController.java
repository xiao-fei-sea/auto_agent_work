package com.office.ai.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.office.ai.dto.ExecuteDTO;
import com.office.ai.service.AgentExecutionService;
import com.office.ai.vo.ExecutionSubmitVO;
import com.office.common.result.Result;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * Agent 执行接口（W4.4.3）。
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
}

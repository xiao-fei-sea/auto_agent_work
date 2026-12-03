package com.office.ai.service.impl;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.office.ai.coordinator.Coordinator;
import com.office.ai.cache.ExecutionStatusCache;
import com.office.ai.dto.ConfirmDTO;
import com.office.ai.dto.ExecuteDTO;
import com.office.ai.dto.ExecutionQueryDTO;
import com.office.ai.entity.AgentExecution;
import com.office.ai.entity.AgentStep;
import com.office.ai.entity.AgentToolCall;
import com.office.ai.mapper.AgentExecutionMapper;
import com.office.ai.mapper.AgentStepMapper;
import com.office.ai.mapper.AgentToolCallMapper;
import com.office.ai.planner.AgentPlan;
import com.office.ai.planner.AgentStepPlan;
import com.office.ai.service.AgentExecutionService;
import com.office.ai.service.AgentSessionService;
import com.office.ai.support.JsonUtils;
import com.office.ai.vo.ExecutionDetailVO;
import com.office.ai.vo.ExecutionItemVO;
import com.office.ai.vo.ExecutionSubmitVO;
import com.office.ai.vo.StepVO;
import com.office.ai.vo.ToolCallVO;
import com.office.common.annotation.OperationLog;
import com.office.common.exception.BusinessException;
import com.office.common.result.PageResult;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;
import com.office.common.utils.SecurityUtils;

import jakarta.annotation.Resource;

/**
 * Agent 执行服务实现（W4.4.3 / W4.4.4）。
 *
 * <p>身份一律取自认证上下文；携带会话 ID 时校验会话归属，避免跨用户提交。
 * 执行记录只对发起人本人与超级管理员可见。</p>
 */
@Service
public class AgentExecutionServiceImpl implements AgentExecutionService {

    private static final long MAX_PAGE_SIZE = 100L;

    @Resource
    private Coordinator coordinator;

    @Resource
    private AgentSessionService sessionService;

    @Resource
    private AgentExecutionMapper executionMapper;

    @Resource
    private AgentStepMapper stepMapper;

    @Resource
    private AgentToolCallMapper toolCallMapper;

    @Resource
    private ExecutionStatusCache statusCache;

    @Override
    @OperationLog(module = "Agent 执行", operation = "提交执行")
    public ExecutionSubmitVO submit(ExecuteDTO dto) {
        LoginUser loginUser = SecurityUtils.requireLogin();
        Long sessionId = dto.getSessionId();
        if (sessionId != null) {
            sessionService.requireOwned(sessionId);
        }
        return coordinator.submit(loginUser, dto.getUserRequest().trim(), sessionId);
    }

    @Override
    public ExecutionDetailVO detail(Long id) {
        AgentExecution execution = requireVisible(id);
        ExecutionDetailVO vo = new ExecutionDetailVO();
        vo.setId(execution.getId());
        vo.setExecutionNo(execution.getExecutionNo());
        vo.setUserRequest(execution.getUserRequest());
        // 轮询快路径：优先读状态缓存，未命中回源数据库（W5.3.1）
        String cachedStatus = statusCache.get(execution.getId());
        vo.setStatus(cachedStatus == null ? execution.getStatus() : cachedStatus);
        vo.setTotalSteps(execution.getTotalSteps());
        vo.setSuccessSteps(execution.getSuccessSteps());
        vo.setFailedSteps(execution.getFailedSteps());
        vo.setStartTime(execution.getStartTime());
        vo.setEndTime(execution.getEndTime());
        vo.setCreateTime(execution.getCreateTime());

        AgentPlan plan = JsonUtils.fromJson(execution.getExecutionPlan(), AgentPlan.class);
        Map<String, List<String>> dependsOnMap = new HashMap<>();
        if (plan != null) {
            vo.setGoal(plan.getGoal());
            // 计划中的依赖关系用于前端展示 DAG 摘要（W6.3.4）
            for (AgentStepPlan planStep : plan.stepMap().values()) {
                dependsOnMap.put(planStep.getStepId(),
                        planStep.getDependsOn() == null ? List.of() : planStep.getDependsOn());
            }
        }
        Object message = JsonUtils.toMap(execution.getFinalResult()).get("message");
        if (message != null) {
            vo.setMessage(String.valueOf(message));
        }

        Map<Long, List<ToolCallVO>> toolCalls = loadToolCalls(execution.getId());
        List<StepVO> steps = new ArrayList<>();
        for (AgentStep step : stepMapper.selectByExecution(execution.getId())) {
            StepVO stepVO = toStepVO(step, toolCalls.getOrDefault(step.getId(), List.of()));
            stepVO.setDependsOn(dependsOnMap.getOrDefault(step.getStepCode(), List.of()));
            steps.add(stepVO);
        }
        vo.setSteps(steps);
        return vo;
    }

    @Override
    public PageResult<ExecutionItemVO> page(ExecutionQueryDTO query) {
        LoginUser loginUser = SecurityUtils.requireLogin();
        long pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1L : query.getPageNum();
        long pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 10L : Math.min(query.getPageSize(), MAX_PAGE_SIZE);

        LambdaQueryWrapper<AgentExecution> wrapper = new LambdaQueryWrapper<AgentExecution>()
                .eq(AgentExecution::getUserId, loginUser.getId());
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(AgentExecution::getStatus, query.getStatus().trim().toUpperCase());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(AgentExecution::getExecutionNo, keyword)
                    .or().like(AgentExecution::getUserRequest, keyword));
        }
        wrapper.orderByDesc(AgentExecution::getCreateTime).orderByDesc(AgentExecution::getId);

        Page<AgentExecution> page = executionMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<ExecutionItemVO> list = page.getRecords().stream().map(this::toItemVO).toList();
        return PageResult.of(page.getTotal(), pageNum, pageSize, list);
    }

    @Override
    @OperationLog(module = "Agent 执行", operation = "人工确认")
    public ExecutionSubmitVO confirm(Long executionId, ConfirmDTO dto) {
        AgentExecution execution = requireVisible(executionId);
        LoginUser loginUser = SecurityUtils.requireLogin();
        return coordinator.confirm(loginUser, execution.getId(), Boolean.TRUE.equals(dto.getConfirmed()),
                dto.getRemark());
    }

    @Override
    @OperationLog(module = "Agent 执行", operation = "取消执行")
    public ExecutionSubmitVO cancel(Long executionId) {
        AgentExecution execution = requireVisible(executionId);
        LoginUser loginUser = SecurityUtils.requireLogin();
        return coordinator.cancel(loginUser, execution.getId());
    }

    /** 校验可见性：本人或超级管理员 */
    private AgentExecution requireVisible(Long id) {
        AgentExecution execution = id == null ? null : executionMapper.selectById(id);
        if (execution == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "执行记录不存在");
        }
        LoginUser loginUser = SecurityUtils.requireLogin();
        boolean superAdmin = loginUser.getRoles() != null && loginUser.getRoles().contains("SUPER_ADMIN");
        if (!superAdmin && !loginUser.getId().equals(execution.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权查看该执行记录");
        }
        return execution;
    }

    /** 工具调用按步骤分组 */
    private Map<Long, List<ToolCallVO>> loadToolCalls(Long executionId) {
        Map<Long, List<ToolCallVO>> grouped = new HashMap<>();
        for (AgentToolCall toolCall : toolCallMapper.selectByExecution(executionId)) {
            if (toolCall.getStepId() == null) {
                continue;
            }
            ToolCallVO vo = new ToolCallVO();
            vo.setId(toolCall.getId());
            vo.setToolName(toolCall.getToolName());
            vo.setStatus(toolCall.getStatus());
            vo.setDuration(toolCall.getDuration());
            vo.setRequestParams(toolCall.getRequestParams());
            vo.setResponseData(toolCall.getResponseData());
            vo.setErrorMessage(toolCall.getErrorMessage());
            vo.setCreateTime(toolCall.getCreateTime());
            grouped.computeIfAbsent(toolCall.getStepId(), key -> new ArrayList<>()).add(vo);
        }
        return grouped;
    }

    private StepVO toStepVO(AgentStep step, List<ToolCallVO> toolCalls) {
        StepVO vo = new StepVO();
        vo.setId(step.getId());
        vo.setStepNo(step.getStepNo());
        vo.setStepCode(step.getStepCode());
        vo.setAgentType(step.getAgentType());
        vo.setActionType(step.getActionType());
        vo.setDescription(step.getDescription());
        vo.setStatus(step.getStatus());
        vo.setRetryCount(step.getRetryCount());
        vo.setStartTime(step.getStartTime());
        vo.setEndTime(step.getEndTime());
        vo.setDuration(durationOf(step.getStartTime(), step.getEndTime()));

        Map<String, Object> output = JsonUtils.toMap(step.getOutputData());
        Object message = output.get("message");
        if (message != null) {
            vo.setMessage(String.valueOf(message));
        }
        vo.setData(output.get("data"));
        vo.setToolCalls(toolCalls);
        return vo;
    }

    private ExecutionItemVO toItemVO(AgentExecution execution) {
        ExecutionItemVO vo = new ExecutionItemVO();
        vo.setId(execution.getId());
        vo.setExecutionNo(execution.getExecutionNo());
        vo.setUserRequest(execution.getUserRequest());
        vo.setStatus(execution.getStatus());
        vo.setTotalSteps(execution.getTotalSteps());
        vo.setSuccessSteps(execution.getSuccessSteps());
        vo.setFailedSteps(execution.getFailedSteps());
        vo.setStartTime(execution.getStartTime());
        vo.setEndTime(execution.getEndTime());
        vo.setCreateTime(execution.getCreateTime());
        return vo;
    }

    private Long durationOf(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            return null;
        }
        return Duration.between(start, end).toMillis();
    }
}

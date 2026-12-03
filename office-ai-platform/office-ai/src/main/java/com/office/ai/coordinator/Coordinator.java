package com.office.ai.coordinator;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.office.ai.agent.AgentContext;
import com.office.ai.agent.AgentRegistry;
import com.office.ai.agent.AgentResult;
import com.office.ai.agent.AgentStateMachine;
import com.office.ai.agent.ExecutionStatus;
import com.office.ai.entity.AgentExecution;
import com.office.ai.entity.AgentStep;
import com.office.ai.mapper.AgentExecutionMapper;
import com.office.ai.mapper.AgentStepMapper;
import com.office.ai.planner.AgentPlan;
import com.office.ai.planner.AgentStepPlan;
import com.office.ai.planner.DagUtils;
import com.office.ai.planner.PlanValidator;
import com.office.ai.planner.PlannerAgent;
import com.office.ai.support.AgentSecurityContext;
import com.office.ai.support.JsonUtils;
import com.office.ai.tool.ToolContext;
import com.office.ai.vo.ExecutionSubmitVO;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;
import com.office.system.service.SysUserService;

import jakarta.annotation.Resource;

/**
 * 多 Agent 编排器（W4.4.3）。
 *
 * <p>主流程：创建执行记录 → Planner 生成计划 → 计划校验 → 计划与步骤落库 →
 * 按 DAG 逐轮派发可执行步骤（无依赖关系的步骤并行）→ 汇总最终结果与计数。</p>
 *
 * <p>步骤执行前以发起人身份绑定安全上下文，保证异步线程中的业务 Service
 * 取到可信身份；本版本为同步执行，异步消息驱动见第 5 周。</p>
 */
@Component
public class Coordinator {

    private static final Logger log = LoggerFactory.getLogger(Coordinator.class);

    private static final DateTimeFormatter NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    @Resource
    private AgentExecutionMapper executionMapper;

    @Resource
    private AgentStepMapper stepMapper;

    @Resource
    private PlannerAgent plannerAgent;

    @Resource
    private PlanValidator planValidator;

    @Resource
    private AgentRegistry agentRegistry;

    @Resource
    private SysUserService sysUserService;

    @Resource(name = "agentExecutorPool")
    private ThreadPoolTaskExecutor agentExecutorPool;

    /**
     * 提交并同步执行一次需求。
     *
     * @param loginUser   发起人（来自可信认证上下文）
     * @param userRequest 用户原始需求
     * @param sessionId   关联会话 ID，可空
     */
    public ExecutionSubmitVO submit(LoginUser loginUser, String userRequest, Long sessionId) {
        AgentExecution execution = createExecution(loginUser, userRequest, sessionId);
        try {
            AgentPlan plan = planValidator.validate(plannerAgent.plan(userRequest));
            savePlan(execution.getId(), plan);
            run(execution.getId());
        } catch (BusinessException e) {
            failExecution(execution.getId(), e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("执行 {} 异常终止", execution.getId(), e);
            failExecution(execution.getId(), "执行异常：" + e.getMessage());
            throw new BusinessException(ResultCode.SERVER_ERROR, "任务执行失败：" + e.getMessage());
        }
        return toSubmitVO(executionMapper.selectById(execution.getId()));
    }

    /**
     * 执行已落库的计划：按 DAG 逐轮派发，直到没有可执行步骤。
     *
     * @param executionId 执行主表 ID
     */
    public void run(Long executionId) {
        AgentExecution execution = executionMapper.selectById(executionId);
        if (execution == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "执行记录不存在：" + executionId);
        }
        AgentPlan plan = JsonUtils.fromJson(execution.getExecutionPlan(), AgentPlan.class);
        if (plan == null || plan.getSteps() == null || plan.getSteps().isEmpty()) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "执行计划为空，无法调度");
        }
        LoginUser loginUser = sysUserService.loadLoginUser(execution.getUserId());
        if (loginUser == null) {
            failExecution(executionId, "发起人不存在或已被禁用，无法执行");
            return;
        }

        markRunning(executionId);

        Map<String, AgentStep> stepIndex = new LinkedHashMap<>();
        for (AgentStep step : stepMapper.selectByExecution(executionId)) {
            stepIndex.put(step.getStepCode(), step);
        }
        ConcurrentMap<String, ExecutionStatus> statuses = new ConcurrentHashMap<>();
        for (AgentStepPlan step : plan.getSteps()) {
            statuses.put(step.getStepId(), ExecutionStatus.PENDING);
        }
        ConcurrentMap<String, Object> variables = new ConcurrentHashMap<>();

        while (true) {
            skipBlockedSteps(plan, statuses, stepIndex);
            List<AgentStepPlan> ready = DagUtils.readySteps(plan.getSteps(), statuses);
            if (ready.isEmpty()) {
                break;
            }
            List<CompletableFuture<Void>> futures = new ArrayList<>();
            for (AgentStepPlan step : ready) {
                futures.add(CompletableFuture.runAsync(() -> {
                    AgentStep entity = stepIndex.get(step.getStepId());
                    if (entity == null) {
                        log.error("执行 {} 缺少步骤记录：{}", executionId, step.getStepId());
                        statuses.put(step.getStepId(), ExecutionStatus.FAILED);
                        return;
                    }
                    executeStep(execution, step, entity, loginUser, statuses, variables);
                }, agentExecutorPool));
            }
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        }

        ExecutionStatus finalStatus = aggregateStatus(statuses);
        finishExecution(executionId, finalStatus, buildFinalResult(plan, finalStatus, executionId));
        log.info("执行 {} 结束，最终状态 {}", executionId, finalStatus);
    }

    // ---------------- 执行记录与计划落库 ----------------

    private AgentExecution createExecution(LoginUser loginUser, String userRequest, Long sessionId) {
        AgentExecution execution = new AgentExecution();
        execution.setExecutionNo("EX" + LocalDateTime.now().format(NO_FORMATTER)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000)));
        execution.setSessionId(sessionId);
        execution.setUserId(loginUser.getId());
        execution.setUserRequest(userRequest);
        execution.setStatus(ExecutionStatus.PENDING.name());
        execution.setTotalSteps(0);
        execution.setSuccessSteps(0);
        execution.setFailedSteps(0);
        executionMapper.insert(execution);
        return execution;
    }

    private void savePlan(Long executionId, AgentPlan plan) {
        AgentExecution update = new AgentExecution();
        update.setId(executionId);
        update.setExecutionPlan(JsonUtils.toJson(plan));
        update.setTotalSteps(plan.getSteps().size());
        executionMapper.updateById(update);

        int stepNo = 1;
        for (AgentStepPlan planStep : plan.getSteps()) {
            AgentStep step = planStep.toStepEntity(executionId, stepNo++);
            // 同一次执行内步骤编码唯一，幂等键用于重复消息去重（W5.2.4）
            step.setIdempotentKey(executionId + ":" + planStep.getStepId());
            stepMapper.insert(step);
        }
    }

    // ---------------- 步骤调度 ----------------

    /** 上游失败/跳过的待执行步骤直接置 SKIPPED，并递归传播到下游 */
    private void skipBlockedSteps(AgentPlan plan, ConcurrentMap<String, ExecutionStatus> statuses,
                                  Map<String, AgentStep> stepIndex) {
        Set<String> failed = new LinkedHashSet<>();
        statuses.forEach((code, status) -> {
            if (status == ExecutionStatus.FAILED || status == ExecutionStatus.SKIPPED
                    || status == ExecutionStatus.CANCELLED) {
                failed.add(code);
            }
        });
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String code : DagUtils.blockedSteps(plan.getSteps(), failed)) {
                if (statuses.get(code) != ExecutionStatus.PENDING) {
                    continue;
                }
                statuses.put(code, ExecutionStatus.SKIPPED);
                failed.add(code);
                AgentStep entity = stepIndex.get(code);
                if (entity != null) {
                    changeStepStatus(entity, ExecutionStatus.SKIPPED);
                }
                changed = true;
            }
        }
    }

    private void executeStep(AgentExecution execution, AgentStepPlan planStep, AgentStep entity,
                             LoginUser loginUser, ConcurrentMap<String, ExecutionStatus> statuses,
                             ConcurrentMap<String, Object> variables) {
        statuses.put(planStep.getStepId(), ExecutionStatus.RUNNING);
        try {
            changeStepStatus(entity, ExecutionStatus.RUNNING);
            entity.setStartTime(LocalDateTime.now());
            entity.setRetryCount(0);
            stepMapper.updateById(entity);

            AgentContext context = buildContext(execution, planStep, entity, loginUser, variables);
            AgentResult result;
            try {
                // 异步线程没有 HTTP 请求携带的认证上下文，必须显式绑定发起人身份
                result = AgentSecurityContext.callAs(loginUser,
                        () -> agentRegistry.get(planStep.getAgent()).execute(context));
            } catch (Exception e) {
                log.error("执行 {} 步骤 {} 调用 Agent 异常", execution.getId(), planStep.getStepId(), e);
                result = AgentResult.fail(ResultCode.SERVER_ERROR.getCode(),
                        "步骤执行异常：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            }
            applyResult(planStep, entity, result, statuses, variables);
        } catch (Exception e) {
            log.error("执行 {} 步骤 {} 落库异常", execution.getId(), planStep.getStepId(), e);
            entity.setStatus(ExecutionStatus.FAILED.name());
            entity.setEndTime(LocalDateTime.now());
            stepMapper.updateById(entity);
            statuses.put(planStep.getStepId(), ExecutionStatus.FAILED);
        }
    }

    /** 结果落库：敏感操作挂起等待确认，成功输出进入后续步骤变量，失败置 FAILED */
    private void applyResult(AgentStepPlan planStep, AgentStep entity, AgentResult result,
                             ConcurrentMap<String, ExecutionStatus> statuses,
                             ConcurrentMap<String, Object> variables) {
        entity.setEndTime(LocalDateTime.now());
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("success", result.isSuccess());
        output.put("message", result.getMessage());
        output.put("data", result.getData());
        entity.setOutputData(JsonUtils.toJson(output));

        if (result.isNeedConfirm()) {
            changeStepStatus(entity, ExecutionStatus.WAITING_CONFIRM);
            statuses.put(planStep.getStepId(), ExecutionStatus.WAITING_CONFIRM);
        } else if (result.isSuccess()) {
            changeStepStatus(entity, ExecutionStatus.SUCCESS);
            statuses.put(planStep.getStepId(), ExecutionStatus.SUCCESS);
            if (result.getData() != null) {
                variables.put(planStep.getStepId(), result.getData());
            }
        } else {
            changeStepStatus(entity, ExecutionStatus.FAILED);
            statuses.put(planStep.getStepId(), ExecutionStatus.FAILED);
        }
        stepMapper.updateById(entity);
    }

    /** 状态机校验后更新步骤状态 */
    private void changeStepStatus(AgentStep entity, ExecutionStatus target) {
        AgentStateMachine.transit(entity.getStatus(), target.name());
        entity.setStatus(target.name());
    }

    private AgentContext buildContext(AgentExecution execution, AgentStepPlan planStep, AgentStep entity,
                                      LoginUser loginUser, ConcurrentMap<String, Object> variables) {
        ToolContext toolContext = new ToolContext();
        toolContext.setUserId(loginUser.getId());
        toolContext.setUsername(loginUser.getUsername());
        toolContext.setDeptId(loginUser.getDeptId());
        toolContext.setRoles(loginUser.getRoles());
        toolContext.setPermissions(loginUser.getPermissions());
        toolContext.setExecutionId(execution.getId());
        toolContext.setStepId(entity.getId());
        toolContext.setAgentType(planStep.getAgent());
        toolContext.setSessionId(execution.getSessionId());
        toolContext.setVariables(variables);

        AgentContext context = new AgentContext();
        context.setExecutionId(execution.getId());
        context.setUserId(loginUser.getId());
        context.setSessionId(execution.getSessionId());
        context.setUserRequest(execution.getUserRequest());
        context.setStepCode(planStep.getStepId());
        context.setAction(planStep.getAction());
        context.setStepDescription(planStep.getDescription());
        context.setParams(planStep.getParams() == null
                ? new LinkedHashMap<>() : new LinkedHashMap<>(planStep.getParams()));
        context.setVariables(variables);
        context.setToolContext(toolContext);
        return context;
    }

    // ---------------- 执行状态与结果汇总 ----------------

    private void markRunning(Long executionId) {
        AgentExecution execution = executionMapper.selectById(executionId);
        if (execution == null) {
            return;
        }
        AgentStateMachine.transit(execution.getStatus(), ExecutionStatus.RUNNING.name());
        LambdaUpdateWrapper<AgentExecution> wrapper = new LambdaUpdateWrapper<AgentExecution>()
                .eq(AgentExecution::getId, executionId)
                .set(AgentExecution::getStatus, ExecutionStatus.RUNNING.name())
                .set(AgentExecution::getStartTime, LocalDateTime.now());
        executionMapper.update(null, wrapper);
    }

    /** 计划阶段失败：先进入 RUNNING 再置 FAILED，保证状态流转合法 */
    private void failExecution(Long executionId, String message) {
        AgentExecution execution = executionMapper.selectById(executionId);
        if (execution == null || ExecutionStatus.of(execution.getStatus()) == null
                || ExecutionStatus.of(execution.getStatus()).isTerminal()) {
            return;
        }
        if (ExecutionStatus.PENDING.name().equals(execution.getStatus())) {
            markRunning(executionId);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", message);
        result.put("steps", List.of());
        finishExecution(executionId, ExecutionStatus.FAILED, JsonUtils.toJson(result));
    }

    private ExecutionStatus aggregateStatus(Map<String, ExecutionStatus> statuses) {
        boolean waiting = false;
        boolean failed = false;
        boolean cancelled = false;
        boolean allSuccess = true;
        for (ExecutionStatus status : statuses.values()) {
            waiting = waiting || status == ExecutionStatus.WAITING_CONFIRM;
            failed = failed || status == ExecutionStatus.FAILED;
            cancelled = cancelled || status == ExecutionStatus.CANCELLED;
            allSuccess = allSuccess && status == ExecutionStatus.SUCCESS;
        }
        if (cancelled) {
            return ExecutionStatus.CANCELLED;
        }
        if (waiting) {
            return ExecutionStatus.WAITING_CONFIRM;
        }
        if (failed) {
            return ExecutionStatus.FAILED;
        }
        return allSuccess ? ExecutionStatus.SUCCESS : ExecutionStatus.FAILED;
    }

    /** 汇总计数、结束时间与最终结果 */
    private void finishExecution(Long executionId, ExecutionStatus target, String finalResult) {
        AgentExecution execution = executionMapper.selectById(executionId);
        if (execution == null) {
            return;
        }
        AgentStateMachine.transit(execution.getStatus(), target.name());

        int total = 0;
        int success = 0;
        int failed = 0;
        for (AgentStep step : stepMapper.selectByExecution(executionId)) {
            total++;
            if (ExecutionStatus.SUCCESS.name().equals(step.getStatus())) {
                success++;
            } else if (ExecutionStatus.FAILED.name().equals(step.getStatus())) {
                failed++;
            }
        }

        LambdaUpdateWrapper<AgentExecution> wrapper = new LambdaUpdateWrapper<AgentExecution>()
                .eq(AgentExecution::getId, executionId)
                .set(AgentExecution::getStatus, target.name())
                .set(AgentExecution::getFinalResult, finalResult);
        // 等待人工确认时执行尚未结束，不写结束时间
        if (target.isTerminal() || target == ExecutionStatus.FAILED) {
            wrapper.set(AgentExecution::getEndTime, LocalDateTime.now());
        }
        executionMapper.update(null, wrapper);
        executionMapper.updateCounters(executionId, total, success, failed);
    }

    private String buildFinalResult(AgentPlan plan, ExecutionStatus finalStatus, Long executionId) {
        List<AgentStep> steps = stepMapper.selectByExecution(executionId);
        int success = 0;
        int failed = 0;
        int skipped = 0;
        int waiting = 0;
        List<Map<String, Object>> details = new ArrayList<>();
        for (AgentStep step : steps) {
            ExecutionStatus status = ExecutionStatus.of(step.getStatus());
            if (status == ExecutionStatus.SUCCESS) {
                success++;
            } else if (status == ExecutionStatus.FAILED) {
                failed++;
            } else if (status == ExecutionStatus.SKIPPED) {
                skipped++;
            } else if (status == ExecutionStatus.WAITING_CONFIRM) {
                waiting++;
            }
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("stepId", step.getStepCode());
            detail.put("agent", step.getAgentType());
            detail.put("action", step.getActionType());
            detail.put("description", step.getDescription());
            detail.put("status", step.getStatus());
            detail.put("message", JsonUtils.toMap(step.getOutputData()).get("message"));
            details.add(detail);
        }

        String message;
        if (finalStatus == ExecutionStatus.SUCCESS) {
            message = "执行成功，共 " + success + " 个步骤全部完成";
        } else if (finalStatus == ExecutionStatus.WAITING_CONFIRM) {
            message = "执行已暂停，" + waiting + " 个敏感步骤等待人工确认";
        } else if (finalStatus == ExecutionStatus.CANCELLED) {
            message = "执行已取消";
        } else {
            message = "执行失败，成功 " + success + " 个，失败 " + failed + " 个，跳过 " + skipped + " 个";
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("goal", plan.getGoal());
        summary.put("status", finalStatus.name());
        summary.put("message", message);
        summary.put("totalSteps", steps.size());
        summary.put("successSteps", success);
        summary.put("failedSteps", failed);
        summary.put("skippedSteps", skipped);
        summary.put("steps", details);
        return JsonUtils.toJson(summary);
    }

    private ExecutionSubmitVO toSubmitVO(AgentExecution execution) {
        ExecutionSubmitVO vo = new ExecutionSubmitVO();
        vo.setExecutionId(execution.getId());
        vo.setExecutionNo(execution.getExecutionNo());
        vo.setStatus(execution.getStatus());
        vo.setTotalSteps(execution.getTotalSteps());
        vo.setSuccessSteps(execution.getSuccessSteps());
        vo.setFailedSteps(execution.getFailedSteps());
        return vo;
    }
}

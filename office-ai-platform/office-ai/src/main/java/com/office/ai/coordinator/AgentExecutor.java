package com.office.ai.coordinator;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import com.office.ai.agent.AgentContext;
import com.office.ai.agent.ActionType;
import com.office.ai.agent.AgentRegistry;
import com.office.ai.agent.AgentResult;
import com.office.ai.agent.AgentStateMachine;
import com.office.ai.agent.ExecutionStatus;
import com.office.ai.config.AiProperties;
import com.office.ai.entity.AgentExecution;
import com.office.ai.entity.AgentStep;
import com.office.ai.mapper.AgentStepMapper;
import com.office.ai.planner.AgentStepPlan;
import com.office.ai.service.ConfirmationService;
import com.office.ai.sse.AgentEvent;
import com.office.ai.sse.AgentEventPublisher;
import com.office.ai.support.AgentSecurityContext;
import com.office.ai.support.JsonUtils;
import com.office.ai.tool.ToolContext;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;

import jakarta.annotation.Resource;

/**
 * 步骤执行器（W4.4.5）。
 *
 * <p>职责：以发起人身份在独立线程中执行单个 Agent 步骤，并统一处理
 * 30 秒超时、最多 3 次重试（500ms/1000ms 退避）、幂等（已成功步骤不重复执行）、
 * 状态机流转（PENDING → RUNNING → SUCCESS/FAILED/WAITING_CONFIRM）与异常兜底。</p>
 *
 * <p>步骤状态与输出实时落库，供执行详情与历史分页查询。</p>
 */
@Component
public class AgentExecutor {

    private static final Logger log = LoggerFactory.getLogger(AgentExecutor.class);

    /** 单次步骤执行默认超时（毫秒），可由 {@code AGENT_TOOL_TIMEOUT_MS} 覆盖（W5.4.2） */
    public static final long DEFAULT_STEP_TIMEOUT_MS = 30_000L;

    /** 单步骤最大执行次数（含首次） */
    public static final int MAX_ATTEMPTS = 3;

    /** 首次重试退避（毫秒），第 n 次重试等待 n × 500ms */
    public static final long RETRY_BACKOFF_MS = 500L;

    @Resource
    private AgentRegistry agentRegistry;

    @Resource
    private AgentStepMapper stepMapper;

    @Resource
    private AiProperties aiProperties;

    @Resource
    private ConfirmationService confirmationService;

    @Resource
    private AgentEventPublisher eventPublisher;

    @Resource(name = "agentStepExecutorPool")
    private ThreadPoolTaskExecutor agentStepExecutorPool;

    /**
     * 执行单个步骤。
     *
     * @param execution 执行主表记录
     * @param planStep  计划中的步骤定义
     * @param step      步骤实体（需含主键）
     * @param loginUser 发起人，用于线程内身份绑定
     * @param variables 前序步骤输出
     */
    public AgentResult execute(AgentExecution execution, AgentStepPlan planStep, AgentStep step,
                               LoginUser loginUser, Map<String, Object> variables) {
        AgentStep current = stepMapper.selectById(step.getId());
        if (current == null) {
            return AgentResult.fail(ResultCode.NOT_FOUND.getCode(), "步骤记录不存在：" + step.getId());
        }
        if (ExecutionStatus.SUCCESS.name().equals(current.getStatus())) {
            // 幂等：已成功步骤直接返回历史结果，不重复产生业务数据
            return cachedResult(current);
        }
        ExecutionStatus status = ExecutionStatus.of(current.getStatus());
        if (status == ExecutionStatus.WAITING_CONFIRM || status == ExecutionStatus.CANCELLED
                || status == ExecutionStatus.SKIPPED) {
            return AgentResult.fail(ResultCode.EXEC_CANCELLED.getCode(),
                    "步骤当前状态为 " + current.getStatus() + "，不再执行");
        }

        step.setStatus(current.getStatus());
        if (planStep.isNeedConfirm()) {
            // 敏感步骤不直接执行：写确认记录并挂起，等待发起人处理（W5.5.3）
            return suspendForConfirm(execution, planStep, step);
        }
        AgentContext context = buildContext(execution, planStep, step, loginUser, variables);
        AgentResult result = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            markRunning(step, attempt - 1);
            result = invoke(context, loginUser, planStep);
            if (result.isSuccess() || result.isNeedConfirm()) {
                break;
            }
            log.warn("执行 {} 步骤 {} 第 {} 次失败：{}", execution.getId(), planStep.getStepId(),
                    attempt, result.getMessage());
            if (attempt < MAX_ATTEMPTS) {
                markRetrying(step);
                sleep(RETRY_BACKOFF_MS * attempt);
            }
        }
        persistResult(step, result);
        return result;
    }

    /**
     * 敏感步骤挂起（W5.5.3）：不调用工具，写 WAITING 确认记录，步骤置 WAITING_CONFIRM。
     *
     * <p>状态流转必须 PENDING → RUNNING → WAITING_CONFIRM，满足状态机约束；
     * 确认记录不设自动执行，超时后仍保持待确认，由发起人显式确认或取消。</p>
     */
    private AgentResult suspendForConfirm(AgentExecution execution, AgentStepPlan planStep, AgentStep step) {
        ActionType action = ActionType.of(planStep.getAction());
        String confirmType = action != null && action.getConfirmType() != null && !action.getConfirmType().isBlank()
                ? action.getConfirmType() : "SENSITIVE_ACTION";
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("needConfirm", true);
        data.put("confirmType", confirmType);
        data.put("params", planStep.getParams());
        String message = "敏感操作需人工确认：" + planStep.getDescription();

        AgentStateMachine.transit(step.getStatus(), ExecutionStatus.RUNNING.name());
        if (stepMapper.casStatus(step.getId(), step.getStatus(), ExecutionStatus.RUNNING.name()) > 0) {
            AgentStateMachine.transit(ExecutionStatus.RUNNING.name(), ExecutionStatus.WAITING_CONFIRM.name());
            stepMapper.casStatus(step.getId(), ExecutionStatus.RUNNING.name(),
                    ExecutionStatus.WAITING_CONFIRM.name());
        }
        step.setStatus(ExecutionStatus.WAITING_CONFIRM.name());
        step.setStartTime(LocalDateTime.now());
        step.setEndTime(LocalDateTime.now());
        step.setOutputData(JsonUtils.toJson(Map.of(
                "success", false,
                "message", message,
                "data", data)));
        stepMapper.updateById(step);

        confirmationService.createWaiting(execution, step, confirmType, buildConfirmContent(execution, planStep));
        eventPublisher.publish(AgentEvent.confirm(execution.getId(), planStep.getStepId(), confirmType, message));
        log.info("执行 {} 步骤 {} 进入人工确认（{}）", execution.getId(), planStep.getStepId(), confirmType);
        return AgentResult.needConfirm(confirmType, message, data);
    }

    /** 确认内容：操作用户、原始需求与待执行参数 */
    private String buildConfirmContent(AgentExecution execution, AgentStepPlan planStep) {
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("userRequest", execution.getUserRequest());
        content.put("description", planStep.getDescription());
        content.put("agent", planStep.getAgent());
        content.put("action", planStep.getAction());
        content.put("params", planStep.getParams());
        return JsonUtils.toJson(content);
    }

    // ---------------- 超时与身份绑定 ----------------
    private AgentResult invoke(AgentContext context, LoginUser loginUser, AgentStepPlan planStep) {
        long timeoutMs = stepTimeoutMs();
        Future<AgentResult> future = agentStepExecutorPool.submit(() -> AgentSecurityContext.callAs(loginUser,
                () -> agentRegistry.get(planStep.getAgent()).execute(context)));
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            log.warn("步骤 {} 执行超时（{} 秒）", planStep.getStepId(), timeoutMs / 1000);
            return AgentResult.fail(ResultCode.SERVER_ERROR.getCode(),
                    "步骤执行超时（" + timeoutMs / 1000 + " 秒）");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            return AgentResult.fail(ResultCode.SERVER_ERROR.getCode(), "步骤执行被中断");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            log.error("步骤 {} 执行异常", planStep.getStepId(), cause);
            return AgentResult.fail(ResultCode.SERVER_ERROR.getCode(),
                    "步骤执行异常：" + (cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage()));
        }
    }

    // ---------------- 状态流转与落库 ----------------

    private void markRunning(AgentStep step, int retryCount) {
        String expect = step.getStatus();
        ExecutionStatus current = ExecutionStatus.of(expect);
        if (current == ExecutionStatus.PENDING) {
            AgentStateMachine.transit(current.name(), ExecutionStatus.RUNNING.name());
        } else if (current == ExecutionStatus.FAILED || current == ExecutionStatus.RETRYING) {
            if (current == ExecutionStatus.FAILED) {
                AgentStateMachine.transit(ExecutionStatus.FAILED.name(), ExecutionStatus.RETRYING.name());
            }
            AgentStateMachine.transit(ExecutionStatus.RETRYING.name(), ExecutionStatus.RUNNING.name());
        } else if (current != ExecutionStatus.RUNNING) {
            throw new BusinessException(ResultCode.SERVER_ERROR,
                    "步骤 " + step.getStepCode() + " 状态不允许执行：" + step.getStatus());
        }
        // 统一 CAS（W5.3.3）：状态已被并发修改时放弃执行，避免覆盖他人结果
        if (stepMapper.casStatus(step.getId(), expect, ExecutionStatus.RUNNING.name()) == 0) {
            throw new BusinessException(ResultCode.SERVER_ERROR,
                    "步骤 " + step.getStepCode() + " 状态已被并发修改，放弃执行");
        }
        step.setStatus(ExecutionStatus.RUNNING.name());
        step.setRetryCount(retryCount);
        if (step.getStartTime() == null) {
            step.setStartTime(LocalDateTime.now());
        }
        stepMapper.updateById(step);
    }

    /** 失败后进入重试：RUNNING → FAILED → RETRYING，保证流转合法 */
    private void markRetrying(AgentStep step) {
        AgentStateMachine.transit(ExecutionStatus.RUNNING.name(), ExecutionStatus.FAILED.name());
        if (stepMapper.casStatus(step.getId(), ExecutionStatus.RUNNING.name(), ExecutionStatus.FAILED.name()) == 0) {
            log.warn("步骤 {} 状态已变更，跳过重试标记", step.getStepCode());
            return;
        }
        step.setStatus(ExecutionStatus.FAILED.name());

        AgentStateMachine.transit(ExecutionStatus.FAILED.name(), ExecutionStatus.RETRYING.name());
        stepMapper.casStatus(step.getId(), ExecutionStatus.FAILED.name(), ExecutionStatus.RETRYING.name());
        step.setStatus(ExecutionStatus.RETRYING.name());
    }

    private void persistResult(AgentStep step, AgentResult result) {
        step.setEndTime(LocalDateTime.now());
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("success", result.isSuccess());
        output.put("message", result.getMessage());
        output.put("data", result.getData());
        step.setOutputData(JsonUtils.toJson(output));

        ExecutionStatus target;
        if (result.isNeedConfirm()) {
            target = ExecutionStatus.WAITING_CONFIRM;
        } else if (result.isSuccess()) {
            target = ExecutionStatus.SUCCESS;
        } else {
            target = ExecutionStatus.FAILED;
        }
        AgentStateMachine.transit(step.getStatus(), target.name());
        if (stepMapper.casStatus(step.getId(), step.getStatus(), target.name()) == 0) {
            // 状态已被取消等并发操作改变：仅保留输出供排查，不覆盖状态（W5.5.5）
            log.warn("步骤 {} 状态已变更，结果仅落库输出数据", step.getStepCode());
            AgentStep patch = new AgentStep();
            patch.setId(step.getId());
            patch.setEndTime(step.getEndTime());
            patch.setOutputData(step.getOutputData());
            stepMapper.updateById(patch);
            return;
        }
        step.setStatus(target.name());
        stepMapper.updateById(step);
    }

    private AgentResult cachedResult(AgentStep step) {
        Map<String, Object> output = JsonUtils.toMap(step.getOutputData());
        Object message = output.get("message");
        Map<String, Object> data = JsonUtils.toMap(JsonUtils.toJson(output.get("data")));
        return AgentResult.success(message == null ? "步骤已执行成功，跳过重复执行" : String.valueOf(message), data);
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 读取可配置的步骤超时，未配置或配置非法时取默认值 */
    private long stepTimeoutMs() {
        Integer configured = aiProperties.getToolTimeoutMs();
        return configured == null || configured <= 0 ? DEFAULT_STEP_TIMEOUT_MS : configured;
    }

    // ---------------- 上下文组装 ----------------

    private AgentContext buildContext(AgentExecution execution, AgentStepPlan planStep, AgentStep step,
                                      LoginUser loginUser, Map<String, Object> variables) {
        ToolContext toolContext = new ToolContext();
        toolContext.setUserId(loginUser.getId());
        toolContext.setUsername(loginUser.getUsername());
        toolContext.setDeptId(loginUser.getDeptId());
        toolContext.setRoles(loginUser.getRoles());
        toolContext.setPermissions(loginUser.getPermissions());
        toolContext.setExecutionId(execution.getId());
        toolContext.setStepId(step.getId());
        toolContext.setStepCode(planStep.getStepId());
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
}

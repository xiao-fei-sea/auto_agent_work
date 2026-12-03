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
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.office.ai.agent.AgentResult;
import com.office.ai.agent.AgentStateMachine;
import com.office.ai.agent.ExecutionStatus;
import com.office.ai.cache.ExecutionStatusCache;
import com.office.ai.cache.RedisKeys;
import com.office.ai.cache.RedisLock;
import com.office.ai.entity.AgentConfirmation;
import com.office.ai.entity.AgentExecution;
import com.office.ai.entity.AgentStep;
import com.office.ai.mapper.AgentExecutionMapper;
import com.office.ai.mapper.AgentStepMapper;
import com.office.ai.mq.AgentMqProducer;
import com.office.ai.planner.AgentPlan;
import com.office.ai.planner.AgentStepPlan;
import com.office.ai.planner.DagUtils;
import com.office.ai.planner.PlanValidator;
import com.office.ai.planner.PlannerAgent;
import com.office.ai.service.ConfirmationService;
import com.office.ai.sse.AgentEvent;
import com.office.ai.sse.AgentEventPublisher;
import com.office.ai.support.JsonUtils;
import com.office.ai.vo.ExecutionSubmitVO;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;
import com.office.admin.service.SysConfigService;
import com.office.system.service.SysUserService;

import jakarta.annotation.Resource;

/**
 * 多 Agent 编排器（W4.4.3 / W5.2.1）。
 *
 * <p>提交阶段只创建执行记录并投递计划消息，接口立即返回 PENDING；
 * 后续由消息驱动分两阶段推进：</p>
 * <ol>
 *   <li>计划阶段 {@link #planExecution(Long)}：Planner 生成计划 → 校验 → 计划与步骤落库 → 投递执行消息；</li>
 *   <li>执行阶段 {@link #executeRound(Long)}：每轮执行当前就绪步骤（无依赖步骤并行），
 *       仍有待执行步骤则自驱动投递下一条执行消息，直至全部终结或进入等待确认。</li>
 * </ol>
 *
 * <p>状态与输出全部落库，因此每一轮都可从数据库重建上下文（变量由前序步骤输出回填），
 * 消息重复投递时按步骤状态幂等跳过。步骤执行前以发起人身份绑定安全上下文。</p>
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
    private AgentExecutor agentExecutor;

    @Resource
    private SysUserService sysUserService;

    @Resource
    private AgentMqProducer agentMqProducer;

    @Resource
    private ExecutionStatusCache statusCache;

    @Resource
    private RedisLock redisLock;

    @Resource
    private SysConfigService sysConfigService;

    @Resource
    private ConfirmationService confirmationService;

    @Resource
    private AgentEventPublisher eventPublisher;

    /** 单次执行最大步骤数配置键（W5.4.4） */
    private static final String CONFIG_MAX_STEPS = "agent.max.steps";

    @Resource(name = "agentExecutorPool")
    private ThreadPoolTaskExecutor agentExecutorPool;

    /**
     * 提交一次需求：落库 PENDING 后投递计划消息，立即返回。
     *
     * @param loginUser   发起人（来自可信认证上下文）
     * @param userRequest 用户原始需求
     * @param sessionId   关联会话 ID，可空
     */
    public ExecutionSubmitVO submit(LoginUser loginUser, String userRequest, Long sessionId) {
        AgentExecution execution = createExecution(loginUser, userRequest, sessionId);
        agentMqProducer.publishPlan(execution.getId());
        log.info("执行 {} 已提交，等待异步规划", execution.getId());
        return toSubmitVO(execution);
    }

    /**
     * 计划阶段：生成、校验并落库执行计划，成功后投递执行消息。
     *
     * <p>重复消息幂等：执行已不处于 PENDING 时直接返回。</p>
     */
    public void planExecution(Long executionId) {
        AgentExecution execution = executionMapper.selectById(executionId);
        if (execution == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "执行记录不存在：" + executionId);
        }
        if (!ExecutionStatus.PENDING.name().equals(execution.getStatus())) {
            log.info("执行 {} 当前状态为 {}，跳过重复规划", executionId, execution.getStatus());
            return;
        }
        AgentPlan plan;
        try {
            plan = planValidator.validate(plannerAgent.plan(execution.getUserRequest()), maxSteps());
            savePlan(executionId, plan);
        } catch (BusinessException e) {
            failExecution(executionId, e.getMessage());
            throw e;
        }
        agentMqProducer.publishExecute(executionId);
        log.info("执行 {} 计划已生成，共 {} 个步骤", executionId, plan.getSteps().size());
        eventPublisher.publish(AgentEvent.plan(executionId, plan.getGoal(), plan.getSteps().size()));
    }

    /**
     * 执行阶段：执行当前一轮就绪步骤，仍有待执行步骤则自驱动下一轮，否则收尾。
     *
     * <p>重复消息幂等：执行已处于终态或等待确认时直接返回；已成功步骤不再重复执行。
     * 同一执行通过 Redis 分布式锁串行处理，未抢到锁说明有其他消费者在推进，本轮直接返回。</p>
     */
    public void executeRound(Long executionId) {
        String lockKey = RedisKeys.executionLock(executionId);
        String owner = redisLock.acquire(lockKey, 3000L, 120_000L);
        if (owner == null) {
            log.info("执行 {} 正由其他消费者处理，跳过本轮调度", executionId);
            return;
        }
        try {
            executeRoundLocked(executionId);
        } finally {
            redisLock.release(lockKey, owner);
        }
    }

    private void executeRoundLocked(Long executionId) {
        AgentExecution execution = executionMapper.selectById(executionId);
        if (execution == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "执行记录不存在：" + executionId);
        }
        ExecutionStatus current = ExecutionStatus.of(execution.getStatus());
        if (current == null || current.isTerminal() || current == ExecutionStatus.WAITING_CONFIRM) {
            log.info("执行 {} 当前状态为 {}，跳过本轮调度", executionId, execution.getStatus());
            return;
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
        ConcurrentMap<String, ExecutionStatus> statuses = new ConcurrentHashMap<>(statusesOf(plan, stepIndex));
        ConcurrentMap<String, Object> variables = new ConcurrentHashMap<>(variablesOf(stepIndex));

        skipBlockedSteps(plan, statuses, stepIndex);
        List<AgentStepPlan> ready = DagUtils.readySteps(plan.getSteps(), statuses);
        if (ready.isEmpty()) {
            advanceOrFinish(executionId, plan, statuses);
            return;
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
        advanceOrFinish(executionId, plan, statuses);
    }

    /**
     * 消息重试耗尽后的兜底（W5.4.1）：把执行置为 FAILED 并记录错误原因。
     *
     * <p>由消费者在消息投递次数超过上限时调用，避免执行记录永久停留在 RUNNING。</p>
     */
    public void markFailed(Long executionId, String reason) {
        log.error("执行 {} 因消息重试耗尽置为失败：{}", executionId, reason);
        failExecution(executionId, reason);
    }

    /** 读取步骤数上限：优先 sys_config，缺省或非法时回退默认 20 */
    private int maxSteps() {
        String value = sysConfigService.getValue(CONFIG_MAX_STEPS, String.valueOf(PlanValidator.MAX_STEPS));
        try {
            int steps = Integer.parseInt(value.trim());
            return steps > 0 ? steps : PlanValidator.MAX_STEPS;
        } catch (NumberFormatException e) {
            log.warn("配置 {} 值非法（{}），使用默认上限 {}", CONFIG_MAX_STEPS, value, PlanValidator.MAX_STEPS);
            return PlanValidator.MAX_STEPS;
        }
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
            // 同一次执行内步骤编码唯一，幂等键用于重复消息去重（W5.2.4 / W5.4.4）
            String idempotentKey = executionId + ":" + planStep.getStepId();
            step.setIdempotentKey(idempotentKey);
            if (stepMapper.selectByIdempotentKey(idempotentKey) != null) {
                log.warn("执行 {} 步骤 {} 已存在，跳过重复创建", executionId, planStep.getStepId());
                continue;
            }
            try {
                stepMapper.insert(step);
            } catch (DuplicateKeyException e) {
                // 唯一索引冲突视为重复消息，直接跳过
                log.warn("执行 {} 步骤 {} 幂等键冲突，跳过重复创建", executionId, planStep.getStepId());
            }
        }
    }

    // ---------------- 步骤调度 ----------------

    /** 从数据库重建步骤状态：计划步骤缺省 PENDING，未入库步骤同样视为 PENDING */
    private Map<String, ExecutionStatus> statusesOf(AgentPlan plan, Map<String, AgentStep> stepIndex) {
        Map<String, ExecutionStatus> statuses = new LinkedHashMap<>();
        for (AgentStepPlan planStep : plan.getSteps()) {
            AgentStep entity = stepIndex.get(planStep.getStepId());
            ExecutionStatus status = entity == null ? ExecutionStatus.PENDING : ExecutionStatus.of(entity.getStatus());
            statuses.put(planStep.getStepId(), status == null ? ExecutionStatus.PENDING : status);
        }
        return statuses;
    }

    /** 从数据库重建步骤间变量：取已成功步骤输出的 data，键为步骤编码 */
    private Map<String, Object> variablesOf(Map<String, AgentStep> stepIndex) {
        Map<String, Object> variables = new LinkedHashMap<>();
        for (AgentStep step : stepIndex.values()) {
            if (!ExecutionStatus.SUCCESS.name().equals(step.getStatus())) {
                continue;
            }
            Object data = JsonUtils.toMap(step.getOutputData()).get("data");
            if (data instanceof Map<?, ?> map) {
                variables.put(step.getStepCode(), JsonUtils.toMap(JsonUtils.toJson(map)));
            }
        }
        return variables;
    }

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
                    String expect = entity.getStatus();
                    AgentStateMachine.transit(expect, ExecutionStatus.SKIPPED.name());
                    if (stepMapper.casStatus(entity.getId(), expect, ExecutionStatus.SKIPPED.name()) > 0) {
                        entity.setStatus(ExecutionStatus.SKIPPED.name());
                        entity.setEndTime(LocalDateTime.now());
                        AgentStep patch = new AgentStep();
                        patch.setId(entity.getId());
                        patch.setEndTime(entity.getEndTime());
                        // 记录跳过原因，便于执行详情排查（W5.4.3）
                        Map<String, Object> output = new LinkedHashMap<>();
                        output.put("success", false);
                        output.put("message", "上游步骤失败或已跳过，本步骤不再执行");
                        patch.setOutputData(JsonUtils.toJson(output));
                        stepMapper.updateById(patch);
                        eventPublisher.publish(AgentEvent.step(entity.getExecutionId(), entity.getAgentType(), code,
                                ExecutionStatus.SKIPPED.name(), "上游步骤失败或已跳过，本步骤不再执行"));
                    }
                }
                changed = true;
            }
        }
    }

    /** 交由步骤执行器完成超时、重试、幂等与状态落库，这里只同步内存状态与步骤间变量 */
    private void executeStep(AgentExecution execution, AgentStepPlan planStep, AgentStep entity,
                             LoginUser loginUser, ConcurrentMap<String, ExecutionStatus> statuses,
                             ConcurrentMap<String, Object> variables) {
        statuses.put(planStep.getStepId(), ExecutionStatus.RUNNING);
        eventPublisher.publish(AgentEvent.step(execution.getId(), planStep.getAgent(), planStep.getStepId(),
                ExecutionStatus.RUNNING.name(), "步骤开始执行：" + planStep.getDescription()));
        AgentResult result;
        try {
            result = agentExecutor.execute(execution, planStep, entity, loginUser, variables);
        } catch (Exception e) {
            log.error("执行 {} 步骤 {} 异常", execution.getId(), planStep.getStepId(), e);
            result = AgentResult.fail(ResultCode.SERVER_ERROR.getCode(),
                    "步骤执行异常：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
        if (result.isNeedConfirm()) {
            statuses.put(planStep.getStepId(), ExecutionStatus.WAITING_CONFIRM);
        } else if (result.isSuccess()) {
            statuses.put(planStep.getStepId(), ExecutionStatus.SUCCESS);
            if (result.getData() != null) {
                variables.put(planStep.getStepId(), result.getData());
            }
        } else {
            statuses.put(planStep.getStepId(), ExecutionStatus.FAILED);
        }
        eventPublisher.publish(AgentEvent.step(execution.getId(), planStep.getAgent(), planStep.getStepId(),
                statuses.get(planStep.getStepId()).name(), result.getMessage()));
    }

    /** 本轮结束后判断：等待确认则暂停，仍有待执行步骤则投递下一轮，否则汇总收尾 */
    private void advanceOrFinish(Long executionId, AgentPlan plan, Map<String, ExecutionStatus> statuses) {
        boolean pending = false;
        boolean waiting = false;
        for (ExecutionStatus status : statuses.values()) {
            pending = pending || status == ExecutionStatus.PENDING;
            waiting = waiting || status == ExecutionStatus.WAITING_CONFIRM;
        }
        if (waiting) {
            finishExecution(executionId, ExecutionStatus.WAITING_CONFIRM,
                    buildFinalResult(plan, ExecutionStatus.WAITING_CONFIRM, executionId));
            return;
        }
        if (pending) {
            agentMqProducer.publishExecute(executionId);
            return;
        }
        ExecutionStatus finalStatus = aggregateStatus(statuses);
        finishExecution(executionId, finalStatus, buildFinalResult(plan, finalStatus, executionId));
        log.info("执行 {} 结束，最终状态 {}", executionId, finalStatus);
    }

    // ---------------- 执行状态与结果汇总 ----------------
    private void markRunning(Long executionId) {
        AgentExecution execution = executionMapper.selectById(executionId);
        if (execution == null) {
            return;
        }
        ExecutionStatus current = ExecutionStatus.of(execution.getStatus());
        if (current == ExecutionStatus.RUNNING) {
            // 多轮推进时已是运行态，无需重复流转
            statusCache.put(executionId, ExecutionStatus.RUNNING.name());
            return;
        }
        AgentStateMachine.transit(execution.getStatus(), ExecutionStatus.RUNNING.name());
        if (executionMapper.casStatus(executionId, execution.getStatus(), ExecutionStatus.RUNNING.name()) == 0) {
            log.warn("执行 {} 状态已被并发修改，跳过运行态标记", executionId);
            return;
        }
        // 仅首次进入运行态记录开始时间
        LambdaUpdateWrapper<AgentExecution> wrapper = new LambdaUpdateWrapper<AgentExecution>()
                .eq(AgentExecution::getId, executionId)
                .isNull(AgentExecution::getStartTime)
                .set(AgentExecution::getStartTime, LocalDateTime.now());
        executionMapper.update(null, wrapper);
        statusCache.put(executionId, ExecutionStatus.RUNNING.name());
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
        boolean failed = false;
        boolean cancelled = false;
        boolean allSuccess = true;
        for (ExecutionStatus status : statuses.values()) {
            failed = failed || status == ExecutionStatus.FAILED;
            cancelled = cancelled || status == ExecutionStatus.CANCELLED;
            allSuccess = allSuccess && status == ExecutionStatus.SUCCESS;
        }
        if (cancelled) {
            return ExecutionStatus.CANCELLED;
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
        ExecutionStatus current = ExecutionStatus.of(execution.getStatus());
        if (current == null) {
            return;
        }
        if (current != target) {
            AgentStateMachine.transit(current.name(), target.name());
            // 统一 CAS（W5.3.3）：状态已被并发修改时不覆盖他人结果
            if (executionMapper.casStatus(executionId, current.name(), target.name()) == 0) {
                log.warn("执行 {} 当前状态与期望不一致，跳过收尾", executionId);
                return;
            }
        }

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
        statusCache.put(executionId, target.name());

        // 推送结束事件（W6.2.3）：等待确认不是终态，不关闭事件流
        if (target != ExecutionStatus.WAITING_CONFIRM) {
            // 数据库 DATETIME 精度为秒且四舍五入，可能略晚于实际开始时间，耗时下限取 0
            long duration = execution.getStartTime() == null ? 0L
                    : Math.max(0L, java.time.Duration.between(execution.getStartTime(), LocalDateTime.now()).toMillis());
            Object message = JsonUtils.toMap(finalResult).get("message");
            eventPublisher.publish(AgentEvent.finish(executionId, target.name(), total, success, failed,
                    duration, message == null ? null : String.valueOf(message), finalResult));
        }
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

    /**
     * 处理人工确认（W5.5.4）。
     *
     * <p>确认：确认记录置 CONFIRMED，把该步骤在已落库计划中的 needConfirm 改为 false、
     * 步骤状态重置为 PENDING 后重新投递执行消息，由下一轮调度正常执行；</p>
     * <p>拒绝：确认记录置 REJECTED，步骤置 CANCELLED，下游待执行步骤级联 SKIPPED，
     * 执行置 CANCELLED 并汇总最终结果。</p>
     *
     * @param loginUser   处理人（发起人本人或超级管理员，由服务层校验）
     * @param executionId 执行 ID
     * @param confirmed   是否确认继续
     * @param remark      处理备注
     */
    public ExecutionSubmitVO confirm(LoginUser loginUser, Long executionId, boolean confirmed, String remark) {
        AgentExecution execution = executionMapper.selectById(executionId);
        if (execution == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "执行记录不存在：" + executionId);
        }
        if (!ExecutionStatus.WAITING_CONFIRM.name().equals(execution.getStatus())) {
            throw new BusinessException(ResultCode.PLAN_INVALID,
                    "执行当前状态为 " + execution.getStatus() + "，不支持人工确认");
        }
        AgentConfirmation confirmation = confirmationService.findWaiting(executionId);
        if (confirmation == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "该执行没有待处理的确认记录");
        }
        String targetStatus = confirmed ? ConfirmationService.STATUS_CONFIRMED : ConfirmationService.STATUS_REJECTED;
        if (!confirmationService.handle(confirmation.getId(), targetStatus, loginUser.getId(), remark)) {
            throw new BusinessException(ResultCode.CONFIRM_HANDLED, "该确认记录已被处理，请刷新后重试");
        }
        AgentStep step = stepMapper.selectById(confirmation.getStepId());
        if (step == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "确认对应的步骤不存在");
        }
        if (confirmed) {
            resumeConfirmedStep(execution, step);
        } else {
            cancelAfterReject(execution, step);
        }
        return toSubmitVO(executionMapper.selectById(executionId));
    }

    /** 确认后继续：计划中去掉确认标记，步骤重置为 PENDING 并重新入队 */
    private void resumeConfirmedStep(AgentExecution execution, AgentStep step) {
        if (executionMapper.casStatus(execution.getId(), ExecutionStatus.WAITING_CONFIRM.name(),
                ExecutionStatus.RUNNING.name()) == 0) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "执行状态已变化，请刷新后重试");
        }
        // 步骤重新入队：WAITING_CONFIRM → PENDING 为受控重置，清除上一次挂起产生的输出
        if (stepMapper.casStatus(step.getId(), ExecutionStatus.WAITING_CONFIRM.name(),
                ExecutionStatus.PENDING.name()) == 0) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "步骤状态已变化，请刷新后重试");
        }
        LambdaUpdateWrapper<AgentStep> reset = new LambdaUpdateWrapper<AgentStep>()
                .eq(AgentStep::getId, step.getId())
                .set(AgentStep::getOutputData, null)
                .set(AgentStep::getStartTime, null)
                .set(AgentStep::getEndTime, null);
        stepMapper.update(null, reset);

        // 更新已落库计划：该步骤不再要求确认，避免重新调度时再次挂起
        AgentPlan plan = JsonUtils.fromJson(execution.getExecutionPlan(), AgentPlan.class);
        if (plan == null || plan.getSteps() == null) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "执行计划缺失，无法继续执行");
        }
        for (AgentStepPlan planStep : plan.getSteps()) {
            if (step.getStepCode().equals(planStep.getStepId())) {
                planStep.setNeedConfirm(false);
                break;
            }
        }
        AgentExecution patch = new AgentExecution();
        patch.setId(execution.getId());
        patch.setExecutionPlan(JsonUtils.toJson(plan));
        executionMapper.updateById(patch);

        statusCache.put(execution.getId(), ExecutionStatus.RUNNING.name());
        agentMqProducer.publishExecute(execution.getId());
        log.info("执行 {} 步骤 {} 已确认，重新入队继续执行", execution.getId(), step.getStepCode());
    }

    /** 拒绝执行：步骤取消，下游级联跳过，执行置 CANCELLED */
    private void cancelAfterReject(AgentExecution execution, AgentStep step) {
        AgentPlan plan = JsonUtils.fromJson(execution.getExecutionPlan(), AgentPlan.class);
        if (plan == null || plan.getSteps() == null) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "执行计划缺失，无法取消下游步骤");
        }
        if (stepMapper.casStatus(step.getId(), ExecutionStatus.WAITING_CONFIRM.name(),
                ExecutionStatus.CANCELLED.name()) == 0) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "步骤状态已变化，请刷新后重试");
        }
        LambdaUpdateWrapper<AgentStep> patch = new LambdaUpdateWrapper<AgentStep>()
                .eq(AgentStep::getId, step.getId())
                .set(AgentStep::getEndTime, LocalDateTime.now())
                .set(AgentStep::getOutputData, JsonUtils.toJson(Map.of(
                        "success", false,
                        "message", "用户拒绝执行该敏感操作")));
        stepMapper.update(null, patch);
        step.setStatus(ExecutionStatus.CANCELLED.name());

        Map<String, AgentStep> stepIndex = new LinkedHashMap<>();
        for (AgentStep entity : stepMapper.selectByExecution(execution.getId())) {
            stepIndex.put(entity.getStepCode(), entity);
        }
        ConcurrentMap<String, ExecutionStatus> statuses = new ConcurrentHashMap<>(statusesOf(plan, stepIndex));
        statuses.put(step.getStepCode(), ExecutionStatus.CANCELLED);
        skipBlockedSteps(plan, statuses, stepIndex);

        finishExecution(execution.getId(), ExecutionStatus.CANCELLED,
                buildFinalResult(plan, ExecutionStatus.CANCELLED, execution.getId()));
        log.info("执行 {} 已被拒绝，相关步骤已取消", execution.getId());
    }

    /**
     * 取消执行（W5.5.5）：发起人可取消 PENDING / RUNNING / WAITING_CONFIRM 的执行。
     *
     * <p>CAS 置执行 CANCELLED，待执行步骤置 SKIPPED、待确认步骤置 CANCELLED，
     * 后续到达的执行消息因执行已终态而直接跳过，不再派发新步骤。</p>
     */
    public ExecutionSubmitVO cancel(LoginUser loginUser, Long executionId) {
        AgentExecution execution = executionMapper.selectById(executionId);
        if (execution == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "执行记录不存在：" + executionId);
        }
        ExecutionStatus current = ExecutionStatus.of(execution.getStatus());
        if (current == null || current.isTerminal()) {
            throw new BusinessException(ResultCode.EXEC_CANCELLED, "执行已结束，无法取消");
        }
        AgentStateMachine.transit(current.name(), ExecutionStatus.CANCELLED.name());
        if (executionMapper.casStatus(executionId, current.name(), ExecutionStatus.CANCELLED.name()) == 0) {
            throw new BusinessException(ResultCode.EXEC_CANCELLED, "执行状态已变化，请刷新后重试");
        }
        statusCache.put(executionId, ExecutionStatus.CANCELLED.name());

        cancelRemainingSteps(executionId);

        AgentPlan plan = JsonUtils.fromJson(execution.getExecutionPlan(), AgentPlan.class);
        if (plan == null || plan.getSteps() == null) {
            plan = new AgentPlan();
            plan.setGoal(execution.getUserRequest());
            plan.setSteps(List.of());
        }
        finishExecution(executionId, ExecutionStatus.CANCELLED,
                buildFinalResult(plan, ExecutionStatus.CANCELLED, executionId));
        log.info("执行 {} 已被用户 {} 取消", executionId, loginUser.getUsername());
        return toSubmitVO(executionMapper.selectById(executionId));
    }

    /** 取消时收尾步骤：待执行置 SKIPPED、待确认置 CANCELLED，运行中的步骤由执行器自行落定 */
    private void cancelRemainingSteps(Long executionId) {
        for (AgentStep step : stepMapper.selectByExecution(executionId)) {
            ExecutionStatus status = ExecutionStatus.of(step.getStatus());
            if (status == ExecutionStatus.PENDING) {
                if (stepMapper.casStatus(step.getId(), ExecutionStatus.PENDING.name(),
                        ExecutionStatus.SKIPPED.name()) > 0) {
                    AgentStep patch = new AgentStep();
                    patch.setId(step.getId());
                    patch.setEndTime(LocalDateTime.now());
                    patch.setOutputData(JsonUtils.toJson(Map.of(
                            "success", false,
                            "message", "执行已取消，步骤不再执行")));
                    stepMapper.updateById(patch);
                }
            } else if (status == ExecutionStatus.WAITING_CONFIRM) {
                stepMapper.casStatus(step.getId(), ExecutionStatus.WAITING_CONFIRM.name(),
                        ExecutionStatus.CANCELLED.name());
            }
        }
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

package com.office.ai.planner;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.office.ai.agent.ActionType;
import com.office.ai.agent.AgentType;
import com.office.ai.tool.ToolRegistry;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;

import jakarta.annotation.Resource;

/**
 * 计划校验器（W4.2.5）。
 *
 * <p>7 项规则：Agent 白名单、action 与 Agent 匹配、参数类型与必填、依赖引用存在、
 * 无循环依赖、步骤数 1~20、敏感动作强制 needConfirm。校验通过后返回规范化计划，
 * <b>不信任模型输出</b>（敏感标记由服务端按 action 重算）。</p>
 */
@Component
public class PlanValidator {

    /** 单次执行最大步骤数 */
    public static final int MAX_STEPS = 20;

    /** 工具注册表：用于工具级敏感标记识别（W5.5.2），单元测试直接 new 时允许为空 */
    @Resource
    private ToolRegistry toolRegistry;

    /** 各动作的必填参数 */
    private static final Map<ActionType, Set<String>> REQUIRED_PARAMS = Map.of(
            ActionType.CREATE_TASK, Set.of("title"),
            ActionType.UPDATE_TASK, Set.of("taskId"),
            ActionType.ASSIGN_TASK, Set.of("taskId", "assigneeName"),
            ActionType.CREATE_SCHEDULE, Set.of("title"),
            ActionType.CANCEL_SCHEDULE, Set.of("scheduleId"),
            ActionType.SEND_NOTIFICATION, Set.of("title", "content"));

    /** 必须为数值的参数 */
    private static final Set<String> NUMERIC_PARAMS = Set.of(
            "taskId", "scheduleId", "fileId", "priority", "progress", "status", "scheduleType");

    /**
     * 校验并规范化执行计划（步骤上限取默认 20）。
     *
     * @throws BusinessException 2001 计划非法 / 2002 Agent 不存在 / 2003 循环依赖 / 2004 步骤超限
     */
    public AgentPlan validate(AgentPlan plan) {
        return validate(plan, MAX_STEPS);
    }

    /**
     * 校验并规范化执行计划。
     *
     * @param maxSteps 步骤数上限，非正数时回退默认值；由调用方读取 {@code sys_config.agent.max.steps}（W5.4.4）
     * @throws BusinessException 2001 计划非法 / 2002 Agent 不存在 / 2003 循环依赖 / 2004 步骤超限
     */
    public AgentPlan validate(AgentPlan plan, int maxSteps) {
        if (plan == null || plan.getSteps() == null || plan.getSteps().isEmpty()) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "执行计划为空");
        }
        int limit = maxSteps > 0 ? maxSteps : MAX_STEPS;
        List<AgentStepPlan> steps = plan.getSteps();
        if (steps.size() > limit) {
            throw new BusinessException(ResultCode.TOO_MANY_STEPS,
                    "执行步骤数 " + steps.size() + " 超过上限 " + limit);
        }

        // 规则 1/2/3/7：逐步骤校验并规范化
        Set<String> stepIds = new LinkedHashSet<>();
        for (int index = 0; index < steps.size(); index++) {
            AgentStepPlan step = steps.get(index);
            if (step == null) {
                throw new BusinessException(ResultCode.PLAN_INVALID, "第 " + (index + 1) + " 个步骤为空");
            }
            normalizeBasics(step, index);
            if (!stepIds.add(step.getStepId())) {
                throw new BusinessException(ResultCode.PLAN_INVALID, "步骤编码重复：" + step.getStepId());
            }

            AgentType agentType = AgentType.of(step.getAgent());
            if (agentType == null) {
                throw new BusinessException(ResultCode.AGENT_NOT_EXIST, "Agent 不存在：" + step.getAgent());
            }
            ActionType action = ActionType.of(step.getAction());
            if (action == null) {
                throw new BusinessException(ResultCode.PLAN_INVALID, "动作不存在：" + step.getAction());
            }
            if (!agentType.supports(action)) {
                throw new BusinessException(ResultCode.PLAN_INVALID,
                        "动作 " + action.name() + " 不属于 Agent[" + agentType.name() + "]");
            }

            // 规则 7：敏感动作强制需要确认，不信任模型输出。
            // 双通道识别（W5.5.2）：动作枚举标记 + 工具注册表标记，任一命中即需确认
            boolean sensitiveByTool = StringUtils.hasText(action.getToolName())
                    && toolRegistry != null && toolRegistry.isSensitive(action.getToolName());
            if (action.isSensitive() || sensitiveByTool) {
                step.setNeedConfirm(true);
            }
            validateParams(step, action);
        }

        // 规则 4：依赖引用必须存在且不能依赖自身
        for (AgentStepPlan step : steps) {
            List<String> dependsOn = step.getDependsOn() == null ? List.of() : step.getDependsOn();
            for (String dependency : dependsOn) {
                if (!stepIds.contains(dependency)) {
                    throw new BusinessException(ResultCode.PLAN_INVALID,
                            "步骤 " + step.getStepId() + " 依赖的步骤不存在：" + dependency);
                }
                if (dependency.equals(step.getStepId())) {
                    throw new BusinessException(ResultCode.PLAN_INVALID,
                            "步骤 " + step.getStepId() + " 不能依赖自身");
                }
            }
        }

        // 规则 5：无循环依赖（复用 DAG 工具，W4.4.1）
        if (DagUtils.hasCycle(DagUtils.buildGraph(steps))) {
            throw new BusinessException(ResultCode.CIRCULAR_DEPENDENCY, "步骤依赖形成循环");
        }

        if (!StringUtils.hasText(plan.getGoal())) {
            plan.setGoal("执行用户需求");
        }
        return plan;
    }

    /** 基础字段规范化：编码去空格、Agent/动作统一大写、依赖去重 */
    private void normalizeBasics(AgentStepPlan step, int index) {
        if (!StringUtils.hasText(step.getStepId())) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "第 " + (index + 1) + " 个步骤缺少 stepId");
        }
        step.setStepId(step.getStepId().trim());
        step.setAgent(step.getAgent() == null ? null : step.getAgent().trim().toUpperCase());
        step.setAction(step.getAction() == null ? null : step.getAction().trim().toUpperCase());
        if (!StringUtils.hasText(step.getDescription())) {
            step.setDescription(step.getAgent() + " " + step.getAction());
        }
        if (step.getParams() == null) {
            step.setParams(new LinkedHashMap<>());
        }
        if (step.getDependsOn() == null) {
            step.setDependsOn(new ArrayList<>());
        } else {
            step.setDependsOn(new ArrayList<>(new LinkedHashSet<>(step.getDependsOn())));
        }
    }

    /** 规则 3：必填参数存在且数值参数可解析 */
    private void validateParams(AgentStepPlan step, ActionType action) {
        Map<String, Object> params = step.getParams();
        for (String required : REQUIRED_PARAMS.getOrDefault(action, Set.of())) {
            Object value = params.get(required);
            if (value == null || !StringUtils.hasText(String.valueOf(value))) {
                throw new BusinessException(ResultCode.PLAN_INVALID,
                        "步骤 " + step.getStepId() + " 缺少必填参数：" + required);
            }
        }
        for (String name : NUMERIC_PARAMS) {
            Object value = params.get(name);
            if (value == null || value instanceof Number) {
                continue;
            }
            String text = String.valueOf(value).trim();
            if (text.isEmpty()) {
                continue;
            }
            try {
                Double.parseDouble(text);
            } catch (NumberFormatException e) {
                throw new BusinessException(ResultCode.PLAN_INVALID,
                        "步骤 " + step.getStepId() + " 参数 " + name + " 应为数值：" + text);
            }
        }
    }

    /** 供测试与调用方查询某动作的必填参数 */
    public static Set<String> requiredParams(ActionType action) {
        return new HashSet<>(REQUIRED_PARAMS.getOrDefault(action, Set.of()));
    }
}

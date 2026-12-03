package com.office.ai.planner;

import java.util.ArrayList;
import java.util.HashMap;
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
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;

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
     * 校验并规范化执行计划。
     *
     * @throws BusinessException 2001 计划非法 / 2002 Agent 不存在 / 2003 循环依赖 / 2004 步骤超限
     */
    public AgentPlan validate(AgentPlan plan) {
        if (plan == null || plan.getSteps() == null || plan.getSteps().isEmpty()) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "执行计划为空");
        }
        List<AgentStepPlan> steps = plan.getSteps();
        if (steps.size() > MAX_STEPS) {
            throw new BusinessException(ResultCode.TOO_MANY_STEPS,
                    "执行步骤数 " + steps.size() + " 超过上限 " + MAX_STEPS);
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

            // 规则 7：敏感动作强制需要确认，不信任模型输出
            if (action.isSensitive()) {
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

        // 规则 5：无循环依赖
        detectCycle(steps);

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

    /** 规则 5：深度优先染色检测循环依赖 */
    private void detectCycle(List<AgentStepPlan> steps) {
        Map<String, List<String>> graph = new HashMap<>();
        for (AgentStepPlan step : steps) {
            graph.put(step.getStepId(), step.getDependsOn());
        }
        Map<String, Integer> colors = new HashMap<>();
        for (AgentStepPlan step : steps) {
            if (visit(step.getStepId(), graph, colors)) {
                throw new BusinessException(ResultCode.CIRCULAR_DEPENDENCY,
                        "步骤依赖形成循环，涉及步骤：" + step.getStepId());
            }
        }
    }

    /** 0 未访问 1 访问中 2 已完成；返回 true 表示发现环 */
    private boolean visit(String node, Map<String, List<String>> graph, Map<String, Integer> colors) {
        Integer color = colors.getOrDefault(node, 0);
        if (color == 1) {
            return true;
        }
        if (color == 2) {
            return false;
        }
        colors.put(node, 1);
        for (String next : graph.getOrDefault(node, List.of())) {
            if (visit(next, graph, colors)) {
                return true;
            }
        }
        colors.put(node, 2);
        return false;
    }

    /** 供测试与调用方查询某动作的必填参数 */
    public static Set<String> requiredParams(ActionType action) {
        return new HashSet<>(REQUIRED_PARAMS.getOrDefault(action, Set.of()));
    }
}
